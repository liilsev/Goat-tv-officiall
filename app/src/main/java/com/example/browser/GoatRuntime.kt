package com.example.browser

import org.mozilla.geckoview.WebExtension
import org.json.JSONObject
import androidx.compose.ui.graphics.toArgb
import android.util.Log
import com.example.ui.designsystem.ColorTheme
import com.example.ui.designsystem.ThemeMode
import com.example.ui.designsystem.GlassStyle
import android.content.Context
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings

/**
 * The one GeckoRuntime of this process. The main browser and the compact link tab share it,
 * so they use the same cookies, logins and extensions. It lives as long as the process.
 */
object GoatRuntime {
    private var runtime: GeckoRuntime? = null
    private var colorScheme = GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM

    /** Hidden built-in extension that gives websites the browser's glass style. */
    const val SITE_GLASS_ID = "site-glass@goatbrowser.app"
    private const val SITE_GLASS_APP = "goat_glass"

    private var glass = JSONObject().put("enabled", false)
    private var glassPort: WebExtension.Port? = null

    private val glassDelegate = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            glassPort = port
            port.setDelegate(object : WebExtension.PortDelegate {
                override fun onDisconnect(port: WebExtension.Port) {
                    if (glassPort === port) glassPort = null
                }
            })
            port.postMessage(glass)
        }
    }

    private fun installSiteGlass(runtime: GeckoRuntime) {
        runtime.webExtensionController
            .ensureBuiltIn("resource://android/assets/site_glass/", SITE_GLASS_ID)
            .accept(
                { extension ->
                    if (extension != null) {
                        extension.setMessageDelegate(glassDelegate, SITE_GLASS_APP)
                        runtime.webExtensionController.setAllowedInPrivateBrowsing(extension, true)
                    }
                },
                { error -> Log.w("GoatRuntime", "Website glass could not be installed", error) }
            )
    }

    /** Whether to offer saving passwords typed into websites. */
    var savePasswords = true
    private var httpsOnly = false
    private var clearPending = false

    fun setHttpsOnly(enabled: Boolean) {
        httpsOnly = enabled
        runtime?.settings?.allowInsecureConnections = insecureLevel()
    }

    /** Cookies and site data are removed as soon as the engine exists. */
    fun clearDataOnStart() {
        clearPending = true
    }

    private fun insecureLevel() =
        if (httpsOnly) GeckoRuntimeSettings.HTTPS_ONLY else GeckoRuntimeSettings.ALLOW_ALL

    /** Websites see the browser's light or dark choice as their preferred color scheme. */
    fun setTheme(themeMode: ThemeMode, glassStyle: GlassStyle, colorTheme: ColorTheme, wallpaper: String = "", picture: String = "") {
        colorScheme = when (if (colorTheme.whiteGlass) ThemeMode.LIGHT else themeMode) {
            ThemeMode.DARK -> GeckoRuntimeSettings.COLOR_SCHEME_DARK
            ThemeMode.LIGHT -> GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            ThemeMode.SYSTEM -> GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
        }
        glass = JSONObject()
            .put("enabled", glassStyle != GlassStyle.SOLID)
            .put("style", glassStyle.name)
            .put("fill", glassStyle.siteFill.toDouble())
            .put("blur", glassStyle.siteBlur)
            .put("tinted", glassStyle.accentMix > 0f)
            .put("accent", String.format("#%06x", colorTheme.accent.toArgb() and 0xFFFFFF))
            .put("white", colorTheme.whiteGlass)
            .put("wallpaper", wallpaper)
            .put("picture", picture)
        runCatching { glassPort?.postMessage(glass) }
        runtime?.settings?.preferredColorScheme = colorScheme
    }

    fun get(context: Context, javaScriptEnabled: Boolean, trackingProtectionEnabled: Boolean): GeckoRuntime {
        val antiTracking = if (trackingProtectionEnabled) {
            ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.STP
        } else {
            ContentBlocking.AntiTracking.NONE
        }
        runtime?.let { existing ->
            existing.settings.javaScriptEnabled = javaScriptEnabled
            existing.settings.contentBlocking.setAntiTracking(antiTracking)
            return existing
        }
        val contentBlocking = ContentBlocking.Settings.Builder()
            .antiTracking(antiTracking)
            .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT)
            .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS)
            .build()
        val settings = GeckoRuntimeSettings.Builder()
            .javaScriptEnabled(javaScriptEnabled)
            .consoleOutput(false)
            .aboutConfigEnabled(false)
            // Lets "Add to Firefox" work on addons.mozilla.org.
            .extensionsWebAPIEnabled(true)
            .automaticFontSizeAdjustment(true)
            .contentBlocking(contentBlocking)
            .preferredColorScheme(colorScheme)
            .allowInsecureConnections(insecureLevel())
            .loginAutofillEnabled(true)
            .build()
        return GeckoRuntime.create(context.applicationContext, settings).also {
            runtime = it
            if (clearPending) {
                clearPending = false
                it.storageController.clearData(org.mozilla.geckoview.StorageController.ClearFlags.ALL)
            }
            it.autocompleteStorageDelegate = LoginBridge(context.applicationContext)
            ReaderMode.install(it)
            installSiteGlass(it)
        }
    }
}
