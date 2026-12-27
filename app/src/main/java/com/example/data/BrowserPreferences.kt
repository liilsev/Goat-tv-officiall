package com.example.data

import com.example.ui.designsystem.CornerStyle
import com.example.ui.designsystem.GlassStyle
import com.example.ui.designsystem.ColorTheme
import com.example.ui.designsystem.Wallpaper
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.browser.SearchEngine
import com.example.ui.designsystem.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.goatPrefsStore: DataStore<Preferences> by preferencesDataStore(
    name = "goat_browser_settings"
)

data class BrowserPreferencesState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorTheme: ColorTheme = ColorTheme.SYSTEM,
    val wallpaper: Wallpaper = Wallpaper.CLASSIC,
    val wallpaperOnSites: Boolean = false,
    val themeFollowsWallpaper: Boolean = false,
    val wallpaperVersion: Long = 0L,
    val wallpaperColor: Int = com.example.ui.designsystem.DEFAULT_WALLPAPER_COLOR,
    val glassStyle: GlassStyle = GlassStyle.CLEAR,
    val cornerStyle: CornerStyle = CornerStyle.ROUND,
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
    val defaultVideoQuality: String = "Highest",
    val defaultAudioFormat: String = "M4A",
    val defaultSubtitleFormat: String = "SRT",
    val maxConcurrentDownloads: Int = 3,
    val pageZoomPercent: Int = 100,
    val activeTabId: String = "",
    val telegramUserId: String = "",
    val telegramUsername: String = "",
    val telegramDisplayName: String = "",
    val telegramAdminStatus: String = "UNLINKED",
    val telegramAdminReason: String = "",
    val telegramPairingCode: String = "",
    val useAppVideoPlayer: Boolean = false,
    val barAtTop: Boolean = false,
    val pipOnLeave: Boolean = false,
    val backgroundPlay: Boolean = false,
    val fixedAddressBar: Boolean = true,
    val httpsOnly: Boolean = false,
    val clearOnExit: Boolean = false,
    val savePasswords: Boolean = true,
    val searchSuggestions: Boolean = true,
)

class BrowserPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_THEME = stringPreferencesKey("color_theme")
        val WALLPAPER = stringPreferencesKey("wallpaper")
        val WALLPAPER_COLOR = intPreferencesKey("wallpaper_color")
        val WALLPAPER_VERSION = longPreferencesKey("wallpaper_version")
        val FOLLOW_WALLPAPER = booleanPreferencesKey("theme_follows_wallpaper")
        val WALLPAPER_ON_SITES = booleanPreferencesKey("wallpaper_on_sites")
        val GLASS_STYLE = stringPreferencesKey("glass_style")
        val CORNER_STYLE = stringPreferencesKey("corner_style")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val TRACKING_PROTECTION = booleanPreferencesKey("tracking_protection")
        val JAVASCRIPT_ENABLED = booleanPreferencesKey("javascript_enabled")
        val BLOCK_3P_COOKIES = booleanPreferencesKey("block_3p_cookies")
        val SHOW_CLOCK = booleanPreferencesKey("show_clock")
        val SHOW_RECENT = booleanPreferencesKey("show_recent")
        val USE_WALLPAPER = booleanPreferencesKey("use_wallpaper")
        val SHOW_WEATHER = booleanPreferencesKey("show_weather")
        val MEDIA_RADAR = booleanPreferencesKey("media_radar_enabled")
        val MEDIA_AUTO_BADGE = booleanPreferencesKey("media_auto_badge")
        val DEFAULT_VIDEO_QUALITY = stringPreferencesKey("default_video_quality")
        val DEFAULT_AUDIO_FORMAT = stringPreferencesKey("default_audio_format")
        val DEFAULT_SUB_FORMAT = stringPreferencesKey("default_subtitle_format")
        val MAX_CONCURRENT_DL = intPreferencesKey("max_concurrent_downloads")
        val PAGE_ZOOM = intPreferencesKey("page_zoom_percent")
        val ACTIVE_TAB_ID = stringPreferencesKey("active_tab_id")
        val TELEGRAM_USER_ID = stringPreferencesKey("telegram_user_id")
        val TELEGRAM_USERNAME = stringPreferencesKey("telegram_username")
        val TELEGRAM_DISPLAY_NAME = stringPreferencesKey("telegram_display_name")
        val TELEGRAM_ADMIN_STATUS = stringPreferencesKey("telegram_admin_status")
        val TELEGRAM_ADMIN_REASON = stringPreferencesKey("telegram_admin_reason")
        val TELEGRAM_PAIRING_CODE = stringPreferencesKey("telegram_pairing_code")
        val USE_APP_VIDEO_PLAYER = booleanPreferencesKey("use_app_video_player")
        val BAR_AT_TOP = booleanPreferencesKey("bar_at_top")
        val PIP_ON_LEAVE = booleanPreferencesKey("pip_on_leave")
        val BACKGROUND_PLAY = booleanPreferencesKey("background_play")
        val FIXED_ADDRESS_BAR = booleanPreferencesKey("fixed_address_bar")
        val HTTPS_ONLY = booleanPreferencesKey("https_only")
        val CLEAR_ON_EXIT = booleanPreferencesKey("clear_on_exit")
        val SAVE_PASSWORDS = booleanPreferencesKey("save_passwords")
        val SEARCH_SUGGESTIONS = booleanPreferencesKey("search_suggestions")
    }

    val stateFlow: Flow<BrowserPreferencesState> = context.goatPrefsStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let { name ->
            runCatching { ThemeMode.valueOf(name) }.getOrNull()
        } ?: ThemeMode.SYSTEM
        val engine = SearchEngine.GOAT_SEARCH
        BrowserPreferencesState(
            themeMode = theme,
            colorTheme = ColorTheme.entries.firstOrNull { it.name == prefs[Keys.COLOR_THEME] } ?: ColorTheme.SYSTEM,
            wallpaper = Wallpaper.entries.firstOrNull { it.name == prefs[Keys.WALLPAPER] } ?: Wallpaper.CLASSIC,
            wallpaperOnSites = prefs[Keys.WALLPAPER_ON_SITES] ?: false,
            themeFollowsWallpaper = prefs[Keys.FOLLOW_WALLPAPER] ?: false,
            wallpaperVersion = prefs[Keys.WALLPAPER_VERSION] ?: 0L,
            wallpaperColor = prefs[Keys.WALLPAPER_COLOR] ?: com.example.ui.designsystem.DEFAULT_WALLPAPER_COLOR,
            glassStyle = GlassStyle.entries.firstOrNull { it.name == prefs[Keys.GLASS_STYLE] } ?: GlassStyle.CLEAR,
            cornerStyle = CornerStyle.entries.firstOrNull { it.name == prefs[Keys.CORNER_STYLE] } ?: CornerStyle.ROUND,
            searchEngine = engine,
            trackingProtectionEnabled = prefs[Keys.TRACKING_PROTECTION] ?: false,
            javaScriptEnabled = prefs[Keys.JAVASCRIPT_ENABLED] ?: true,
            blockThirdPartyCookies = prefs[Keys.BLOCK_3P_COOKIES] ?: true,
            showClockOnHome = prefs[Keys.SHOW_CLOCK] ?: true,
            showRecentOnHome = prefs[Keys.SHOW_RECENT] ?: true,
            useWallpaperOnHome = prefs[Keys.USE_WALLPAPER] ?: true,
            showWeatherWidget = prefs[Keys.SHOW_WEATHER] ?: false,
            mediaRadarEnabled = prefs[Keys.MEDIA_RADAR] ?: true,
            mediaAutoBadge = prefs[Keys.MEDIA_AUTO_BADGE] ?: true,
            defaultVideoQuality = prefs[Keys.DEFAULT_VIDEO_QUALITY] ?: "Highest",
            defaultAudioFormat = prefs[Keys.DEFAULT_AUDIO_FORMAT] ?: "M4A",
            defaultSubtitleFormat = prefs[Keys.DEFAULT_SUB_FORMAT] ?: "SRT",
            maxConcurrentDownloads = prefs[Keys.MAX_CONCURRENT_DL] ?: 3,
            pageZoomPercent = prefs[Keys.PAGE_ZOOM] ?: 100,
            activeTabId = prefs[Keys.ACTIVE_TAB_ID] ?: "",
            telegramUserId = prefs[Keys.TELEGRAM_USER_ID] ?: "",
            telegramUsername = prefs[Keys.TELEGRAM_USERNAME] ?: "",
            telegramDisplayName = prefs[Keys.TELEGRAM_DISPLAY_NAME] ?: "",
            telegramAdminStatus = prefs[Keys.TELEGRAM_ADMIN_STATUS] ?: "UNLINKED",
            telegramAdminReason = prefs[Keys.TELEGRAM_ADMIN_REASON] ?: "",
            telegramPairingCode = prefs[Keys.TELEGRAM_PAIRING_CODE] ?: "",
            useAppVideoPlayer = prefs[Keys.USE_APP_VIDEO_PLAYER] ?: false,
            barAtTop = prefs[Keys.BAR_AT_TOP] ?: false,
            pipOnLeave = prefs[Keys.PIP_ON_LEAVE] ?: false,
            backgroundPlay = prefs[Keys.BACKGROUND_PLAY] ?: false,
            fixedAddressBar = prefs[Keys.FIXED_ADDRESS_BAR] ?: true,
            httpsOnly = prefs[Keys.HTTPS_ONLY] ?: false,
            clearOnExit = prefs[Keys.CLEAR_ON_EXIT] ?: false,
            savePasswords = prefs[Keys.SAVE_PASSWORDS] ?: true,
            searchSuggestions = prefs[Keys.SEARCH_SUGGESTIONS] ?: true,
        )
    }

    /** Settings worth carrying to another install. Telegram links and tab ids stay here. */
    private val backedUp: List<Preferences.Key<*>> = with(Keys) {
        listOf(
            THEME_MODE, COLOR_THEME, WALLPAPER, WALLPAPER_COLOR, FOLLOW_WALLPAPER, WALLPAPER_ON_SITES,
            GLASS_STYLE, CORNER_STYLE, TRACKING_PROTECTION, JAVASCRIPT_ENABLED, BLOCK_3P_COOKIES,
            SHOW_CLOCK, SHOW_RECENT, USE_WALLPAPER, SHOW_WEATHER, MEDIA_RADAR, MEDIA_AUTO_BADGE,
            DEFAULT_VIDEO_QUALITY, DEFAULT_AUDIO_FORMAT, DEFAULT_SUB_FORMAT, MAX_CONCURRENT_DL,
            PAGE_ZOOM, HTTPS_ONLY, CLEAR_ON_EXIT, SAVE_PASSWORDS, SEARCH_SUGGESTIONS, USE_APP_VIDEO_PLAYER, BAR_AT_TOP, PIP_ON_LEAVE, BACKGROUND_PLAY, FIXED_ADDRESS_BAR,
        )
    }

    suspend fun exportSettings(): org.json.JSONObject {
        val prefs = context.goatPrefsStore.data.first()
        return org.json.JSONObject().also { json ->
            backedUp.forEach { key -> prefs[key]?.let { json.put(key.name, it) } }
        }
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun importSettings(json: org.json.JSONObject) = edit { prefs ->
        backedUp.filter { json.has(it.name) }.forEach { key ->
            // The key's declared type decides how the JSON value is read.
            when (key.name) {
                Keys.WALLPAPER_COLOR.name, Keys.MAX_CONCURRENT_DL.name, Keys.PAGE_ZOOM.name ->
                    prefs[key as Preferences.Key<Int>] = json.getInt(key.name)
                else -> when (val value = json.get(key.name)) {
                    is Boolean -> prefs[key as Preferences.Key<Boolean>] = value
                    is String -> prefs[key as Preferences.Key<String>] = value
                }
            }
        }
    }

    suspend fun setHttpsOnly(enabled: Boolean) = edit { it[Keys.HTTPS_ONLY] = enabled }
    suspend fun setSavePasswords(enabled: Boolean) = edit { it[Keys.SAVE_PASSWORDS] = enabled }
    suspend fun setSearchSuggestions(enabled: Boolean) = edit { it[Keys.SEARCH_SUGGESTIONS] = enabled }
    suspend fun setClearOnExit(enabled: Boolean) = edit { it[Keys.CLEAR_ON_EXIT] = enabled }
    suspend fun setColorTheme(theme: ColorTheme) = edit {
        it[Keys.COLOR_THEME] = theme.name
        // Choosing a theme by hand ends following the wallpaper.
        it[Keys.FOLLOW_WALLPAPER] = false
    }
    suspend fun setThemeFollowsWallpaper(enabled: Boolean) = edit { it[Keys.FOLLOW_WALLPAPER] = enabled }
    suspend fun setWallpaper(wallpaper: Wallpaper) = edit { it[Keys.WALLPAPER] = wallpaper.name }
    suspend fun setWallpaperColor(color: Int) = edit {
        it[Keys.WALLPAPER_COLOR] = color
        it[Keys.WALLPAPER] = Wallpaper.COLOR.name
        it[Keys.USE_WALLPAPER] = true
    }
    suspend fun setCustomWallpaper(version: Long) = edit {
        it[Keys.WALLPAPER_VERSION] = version
        it[Keys.WALLPAPER] = Wallpaper.CUSTOM.name
        it[Keys.USE_WALLPAPER] = true
    }
    suspend fun setWallpaperOnSites(enabled: Boolean) = edit { it[Keys.WALLPAPER_ON_SITES] = enabled }
    suspend fun setGlassStyle(style: GlassStyle) = edit { it[Keys.GLASS_STYLE] = style.name }
    suspend fun setCornerStyle(style: CornerStyle) = edit { it[Keys.CORNER_STYLE] = style.name }
    suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setSearchEngine(@Suppress("UNUSED_PARAMETER") engine: SearchEngine) = edit { it[Keys.SEARCH_ENGINE] = SearchEngine.GOAT_SEARCH.id }
    suspend fun setTrackingProtection(enabled: Boolean) = edit { it[Keys.TRACKING_PROTECTION] = enabled }
    suspend fun setJavaScriptEnabled(enabled: Boolean) = edit { it[Keys.JAVASCRIPT_ENABLED] = enabled }
    suspend fun setBlockThirdPartyCookies(enabled: Boolean) = edit { it[Keys.BLOCK_3P_COOKIES] = enabled }
    suspend fun setShowClock(enabled: Boolean) = edit { it[Keys.SHOW_CLOCK] = enabled }
    suspend fun setShowRecent(enabled: Boolean) = edit { it[Keys.SHOW_RECENT] = enabled }
    suspend fun setUseWallpaper(enabled: Boolean) = edit { it[Keys.USE_WALLPAPER] = enabled }
    suspend fun setShowWeather(enabled: Boolean) = edit { it[Keys.SHOW_WEATHER] = enabled }
    suspend fun setMediaRadarEnabled(enabled: Boolean) = edit { it[Keys.MEDIA_RADAR] = enabled }
    suspend fun setMediaAutoBadge(enabled: Boolean) = edit { it[Keys.MEDIA_AUTO_BADGE] = enabled }
    suspend fun setUseAppVideoPlayer(enabled: Boolean) = edit { it[Keys.USE_APP_VIDEO_PLAYER] = enabled }
    suspend fun setBarAtTop(enabled: Boolean) = edit { it[Keys.BAR_AT_TOP] = enabled }
    suspend fun setPipOnLeave(enabled: Boolean) = edit { it[Keys.PIP_ON_LEAVE] = enabled }
    suspend fun setBackgroundPlay(enabled: Boolean) = edit { it[Keys.BACKGROUND_PLAY] = enabled }
    suspend fun setFixedAddressBar(enabled: Boolean) = edit { it[Keys.FIXED_ADDRESS_BAR] = enabled }
    suspend fun setDefaultVideoQuality(value: String) = edit { it[Keys.DEFAULT_VIDEO_QUALITY] = value }
    suspend fun setDefaultAudioFormat(value: String) = edit { it[Keys.DEFAULT_AUDIO_FORMAT] = value }
    suspend fun setDefaultSubtitleFormat(value: String) = edit { it[Keys.DEFAULT_SUB_FORMAT] = value }
    suspend fun setMaxConcurrentDownloads(value: Int) = edit { it[Keys.MAX_CONCURRENT_DL] = value }
    suspend fun setPageZoom(value: Int) = edit { it[Keys.PAGE_ZOOM] = value }
    suspend fun setActiveTabId(id: String) = edit { it[Keys.ACTIVE_TAB_ID] = id }
    suspend fun setTelegramPairingCode(code: String) = edit { it[Keys.TELEGRAM_PAIRING_CODE] = code }
    suspend fun saveTelegramLink(
        userId: String,
        username: String,
        displayName: String,
        adminStatus: String,
        adminReason: String,
    ) = edit {
        it[Keys.TELEGRAM_USER_ID] = userId
        it[Keys.TELEGRAM_USERNAME] = username
        it[Keys.TELEGRAM_DISPLAY_NAME] = displayName
        it[Keys.TELEGRAM_ADMIN_STATUS] = adminStatus
        it[Keys.TELEGRAM_ADMIN_REASON] = adminReason
    }
    fun saveTelegramSession(token: String) { TelegramSessionVault(context).save(token) }
    fun getTelegramSession(): String? = TelegramSessionVault(context).read()
    fun clearTelegramSession() { TelegramSessionVault(context).clear() }

    suspend fun clearTelegramLink() {
        clearTelegramSession()
        edit {
        it[Keys.TELEGRAM_USER_ID] = ""
        it[Keys.TELEGRAM_USERNAME] = ""
        it[Keys.TELEGRAM_DISPLAY_NAME] = ""
        it[Keys.TELEGRAM_ADMIN_STATUS] = "UNLINKED"
        it[Keys.TELEGRAM_ADMIN_REASON] = ""
        it[Keys.TELEGRAM_PAIRING_CODE] = ""
        }
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.goatPrefsStore.edit(block)
    }
}


/** Stores the short-lived ReelRelay app session encrypted with an Android Keystore AES key. */
private class TelegramSessionVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("telegram_session_vault", Context.MODE_PRIVATE)
    private val alias = "goat.reelrelay.session.aes"

    @Synchronized fun save(token: String) {
        require(token.isNotBlank())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    @Synchronized fun read(): String? = runCatching {
        val iv = prefs.getString("iv", null) ?: return null
        val data = prefs.getString("data", null) ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        String(cipher.doFinal(Base64.decode(data, Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrNull()

    @Synchronized fun clear() { prefs.edit().clear().apply() }

    private fun key(): java.security.Key {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? java.security.Key)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
