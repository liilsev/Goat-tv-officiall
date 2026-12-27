package com.example.browser

import com.example.media.DetectedMediaItem
import com.example.media.MediaCategory
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

/** Goat Search's address, and the earlier one that old tabs may still use. */
fun isGoatSearchHost(host: String): Boolean =
    host == "goat-search-engine.liilsev.workers.dev" ||
        host == "goat-search.ai.studio" || host.endsWith(".goat-search.ai.studio")

enum class SearchEngine(
    val id: String,
    val displayName: String,
    val queryTemplate: String,
    val homeUrl: String,
    val shortBadge: String,
) {
    GOAT_SEARCH(
        id = "goat",
        displayName = "Goat Search",
        queryTemplate = "https://goat-search-engine.liilsev.workers.dev/search?q=%s",
        homeUrl = "https://goat-search-engine.liilsev.workers.dev/search",
        shortBadge = "GS"
    );

    fun buildSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.toString())
        return queryTemplate.replace("%s", encoded)
    }

    companion object {
        fun fromId(@Suppress("UNUSED_PARAMETER") id: String): SearchEngine = GOAT_SEARCH
    }
}

object SearchEngineBlocker {
    private val blockedHostRegexes = listOf(
        Regex("^(www\\.|m\\.|mobile\\.|images\\.|search\\.)?google\\.[a-z.]{2,}$"),
        Regex("^(www\\.|m\\.)?bing\\.com$"),
        Regex("^(www\\.|m\\.|lite\\.|html\\.)?duckduckgo\\.com$"),
        Regex("^(www\\.|m\\.|[a-z]{2}\\.)?search\\.yahoo\\.com$"),
        Regex("^(www\\.|m\\.)?yahoo\\.com$"),
        Regex("^search\\.brave\\.com$"),
        Regex("^(www\\.)?startpage\\.com$"),
        Regex("^(www\\.|m\\.)?yandex\\.[a-z.]{2,}$"),
        Regex("^(www\\.)?ecosia\\.org$"),
        Regex("^(www\\.|m\\.)?baidu\\.com$"),
        Regex("^(www\\.)?ask\\.com$"),
        Regex("^(www\\.)?qwant\\.com$"),
        Regex("^(www\\.)?search\\.aol\\.com$"),
        Regex("^(www\\.)?kagi\\.com$"),
        Regex("^(www\\.)?perplexity\\.ai$"),
    )

    private val queryKeys = listOf("q", "p", "query", "text", "wd", "search_query")

    fun isBlockedHost(host: String): Boolean {
        val normalized = host.lowercase().trim().trimEnd('.')
        if (normalized.isBlank() || isGoatSearchHost(normalized)) {
            return false
        }
        return blockedHostRegexes.any { it.matches(normalized) }
    }

    /**
     * Returns a Goat Search URL if [rawUrl] targets a restricted external search engine,
     * preserving any search query parameter as `?q=<encoded>`, or `null` if allowed.
     */
    fun redirectIfBlocked(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return null
        }
        val host = uri.host ?: return null
        if (!isBlockedHost(host)) return null

        val query = extractQueryParam(uri.rawQuery)
        return if (!query.isNullOrBlank()) {
            SearchEngine.GOAT_SEARCH.buildSearchUrl(query)
        } else {
            SearchEngine.GOAT_SEARCH.homeUrl
        }
    }

    private fun extractQueryParam(rawQuery: String?): String? {
        if (rawQuery.isNullOrBlank()) return null
        val pairs = rawQuery.split("&")
        for (key in queryKeys) {
            val match = pairs.firstOrNull { it.startsWith("$key=", ignoreCase = true) }
            if (match != null) {
                val rawVal = match.substringAfter("=")
                return runCatching {
                    java.net.URLDecoder.decode(rawVal, StandardCharsets.UTF_8.toString())
                }.getOrDefault(rawVal).trim().takeIf { it.isNotEmpty() }
            }
        }
        return null
    }
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = HOME_URL,
    val title: String = "New Tab",
    val isPrivate: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Float = 0f,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isSecure: Boolean = false,
    val desktopMode: Boolean = false,
    val groupName: String = "",
    val trackersBlocked: Int = 0,
    val lastAccessedAt: Long = System.currentTimeMillis(),
) {
    val isHomePage: Boolean
        get() = url.isBlank() ||
            url == "about:blank" ||
            url.equals(HOME_URL, ignoreCase = true)

    val isWebUrl: Boolean
        get() = url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    val isGoatSearchUrl: Boolean
        get() {
            if (!isWebUrl) return false
            val host = try {
                URI(url).host.orEmpty().lowercase()
            } catch (_: Exception) {
                ""
            }
            return isGoatSearchHost(host)
        }

    val searchQueryFromUrl: String?
        get() {
            if (!isGoatSearchUrl) return null
            val rawQuery = try {
                URI(url).rawQuery
            } catch (_: Exception) {
                null
            } ?: return null
            val pair = rawQuery.split("&").firstOrNull { it.startsWith("q=", ignoreCase = true) } ?: return null
            val rawVal = pair.substringAfter("=")
            return runCatching {
                java.net.URLDecoder.decode(rawVal, StandardCharsets.UTF_8.toString())
            }.getOrDefault(rawVal).trim().takeIf { it.isNotEmpty() }
        }

    val displayHost: String
        get() = if (isHomePage || isGoatSearchUrl) "" else UrlNormalizer.extractHost(url)

    val displayAddress: String
        get() = when {
            isHomePage -> ""
            isGoatSearchUrl -> searchQueryFromUrl.orEmpty()
            else -> displayHost.ifBlank { url }
        }

    companion object {
        const val HOME_URL = "goat://home"
        const val LEGACY_HOME_URL = "goat://home"
    }
}

data class FindInPageState(
    val active: Boolean = false,
    val query: String = "",
    val currentMatch: Int = 0,
    val totalMatches: Int = 0,
)

data class ExtensionEntry(
    val id: String,
    val name: String,
    val description: String,
    val version: String,
    val enabled: Boolean,
    val isBuiltIn: Boolean = false,
    val permissions: List<String> = emptyList(),
    val optionsUrl: String? = null,
    val optionsOpenInTab: Boolean = true,
    val requiredOrigins: List<String> = emptyList(),
    val optionalPermissions: List<String> = emptyList(),
    val optionalOrigins: List<String> = emptyList(),
    val grantedOptionalPermissions: List<String> = emptyList(),
    val grantedOptionalOrigins: List<String> = emptyList(),
    val allowedInPrivateBrowsing: Boolean = false,
    val creatorName: String = "",
    val homepageUrl: String? = null,
    val amoListingUrl: String? = null,
    val temporary: Boolean = false,
    val hasAction: Boolean = false,
)

data class MozillaAddon(
    val id: String,
    val name: String,
    val summary: String,
    val version: String,
    val downloadUrl: String,
    val listingUrl: String,
    val isMozillaSigned: Boolean,
)

data class StreamPreviewRequest(
    val url: String,
    val title: String,
    val formatLabel: String,
    val pageUrl: String = "",
    val category: MediaCategory = MediaCategory.VIDEO,
    val isLocalFile: Boolean = false,
    val remoteUrl: String = "",
    val showDownloadAction: Boolean = true,
)

data class InlinePlayerState(
    val url: String,
    val title: String,
    val formatLabel: String,
    val pageUrl: String = "",
    val category: MediaCategory = MediaCategory.VIDEO,
    val isAd: Boolean = false,
    val leftRatio: Float = 0f,
    val topRatio: Float = 0f,
    val widthRatio: Float = 1f,
    val heightRatio: Float = 0.35f,
)

enum class BrowserOverlay {
    NONE,
    TABS,
    MEDIA,
    DOWNLOADS,
    BOOKMARKS,
    HISTORY,
    EXTENSIONS,
    SETTINGS,
    MENU,
    ACCOUNT
}

data class TelegramLinkState(
    val botConfigured: Boolean = false,
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val adminStatus: String = "UNLINKED",
    val adminReason: String = "",
    val pairingCode: String = "",
    val isBusy: Boolean = false,
) {
    val isLinked: Boolean get() = userId.toLongOrNull()?.let { it > 0L } == true
    val isAdmin: Boolean get() = adminStatus == "ADMIN"
}

data class BrowserUiState(
    val tabs: List<BrowserTab> = emptyList(),
    val activeTabId: String = "",
    val showPrivateTabsInSwitcher: Boolean = false,
    val overlay: BrowserOverlay = BrowserOverlay.NONE,
    val isAddressBarEditing: Boolean = false,
    val addressInput: String = "",
    val isFullScreen: Boolean = false,
    val findInPage: FindInPageState = FindInPageState(),
    val engineReady: Boolean = false,
    val engineError: String? = null,
    val toastMessage: String? = null,
    val searchEngine: SearchEngine = SearchEngine.GOAT_SEARCH,
    val trackingProtectionEnabled: Boolean = false,
    val javaScriptEnabled: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val showClockOnHome: Boolean = true,
    val showRecentOnHome: Boolean = true,
    val useWallpaperOnHome: Boolean = true,
    val showWeatherWidget: Boolean = false,
    val mediaRadarEnabled: Boolean = true,
    val mediaAutoBadge: Boolean = true,
    val useAppVideoPlayer: Boolean = false,
    val inlinePlayer: InlinePlayerState? = null,
    val defaultVideoQuality: String = "Highest",
    val defaultAudioFormat: String = "M4A",
    val defaultSubtitleFormat: String = "SRT",
    val maxConcurrentDownloads: Int = 3,
    val pageZoomPercent: Int = 100,
    val detectedMedia: List<DetectedMediaItem> = emptyList(),
    val extensions: List<ExtensionEntry> = emptyList(),
    val addonSearchResults: List<MozillaAddon> = emptyList(),
    val addonSearchLoading: Boolean = false,
    val addonSearchError: String? = null,
    val probingHlsId: String? = null,
    val radarConnected: Boolean = false,
    val radarDiagnostic: String = "Initializing Media Radar…",
    val streamPreview: StreamPreviewRequest? = null,
    val telegram: TelegramLinkState = TelegramLinkState(),
) {
    val activeTab: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()

    val normalTabs: List<BrowserTab>
        get() = tabs.filter { !it.isPrivate }

    val privateTabs: List<BrowserTab>
        get() = tabs.filter { it.isPrivate }

    val activeTabCountInMode: Int
        get() = if (activeTab?.isPrivate == true) privateTabs.size else normalTabs.size

    val activePageMedia: List<DetectedMediaItem>
        get() {
            val currentUrl = activeTab?.url.orEmpty()
            if (currentUrl.isBlank() || currentUrl == BrowserTab.LEGACY_HOME_URL || currentUrl == "about:blank") {
                return emptyList()
            }
            val normHost = normalizeHost(UrlNormalizer.extractHost(currentUrl))
            return detectedMedia.filter { item ->
                if (com.example.media.MediaJunkFilter.isJunkMedia(item)) return@filter false
                val itemHost = normalizeHost(item.sourceHost)
                val pageHost = normalizeHost(UrlNormalizer.extractHost(item.pageUrl))
                item.pageUrl == currentUrl ||
                    (normHost.isNotBlank() && (itemHost == normHost || pageHost == normHost || itemHost.endsWith(".$normHost")))
            }
        }

    private fun normalizeHost(host: String): String {
        return host.lowercase()
            .removePrefix("www.")
            .removePrefix("m.")
            .removePrefix("mobile.")
            .trim()
    }
}

object UrlNormalizer {
    private val schemeRegex = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")
    private val hostLikeRegex = Regex("^([a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,}(:\\d+)?(/.*)?$")
    private val localhostRegex = Regex("^localhost(:\\d+)?(/.*)?$", RegexOption.IGNORE_CASE)
    private val ipv4Regex = Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$")

    fun resolveInput(raw: String, @Suppress("UNUSED_PARAMETER") engine: SearchEngine = SearchEngine.GOAT_SEARCH): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return BrowserTab.HOME_URL
        if (trimmed.equals(BrowserTab.HOME_URL, ignoreCase = true) ||
            trimmed.equals(BrowserTab.LEGACY_HOME_URL, ignoreCase = true) ||
            trimmed.equals("about:blank", ignoreCase = true)
        ) {
            return BrowserTab.HOME_URL
        }
        val resolved = when {
            trimmed.contains(" ") -> SearchEngine.GOAT_SEARCH.buildSearchUrl(trimmed)
            schemeRegex.matches(trimmed) -> {
                val lower = trimmed.lowercase()
                if (lower.startsWith("http://") || lower.startsWith("https://")) trimmed
                else SearchEngine.GOAT_SEARCH.buildSearchUrl(trimmed)
            }
            localhostRegex.matches(trimmed) || ipv4Regex.matches(trimmed) -> "http://$trimmed"
            hostLikeRegex.matches(trimmed) -> "https://$trimmed"
            else -> SearchEngine.GOAT_SEARCH.buildSearchUrl(trimmed)
        }
        return SearchEngineBlocker.redirectIfBlocked(resolved) ?: resolved
    }

    fun extractHost(url: String): String {
        return try {
            val uri = URI(url)
            val host = uri.host ?: return url
            host.removePrefix("www.")
        } catch (_: Exception) {
            url.removePrefix("https://").removePrefix("http://").substringBefore("/")
        }
    }

    fun isSecureUrl(url: String): Boolean = url.startsWith("https://", ignoreCase = true)
}
