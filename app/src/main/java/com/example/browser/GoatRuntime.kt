package com.example.browser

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

    /** Glass panels on websites; off when the browser uses the solid style. */
    var glassOnWebsites = true
        private set

    /** Websites see the browser's light or dark choice as their preferred color scheme. */
    fun setTheme(themeMode: ThemeMode, glassStyle: GlassStyle, colorTheme: ColorTheme) {
        colorScheme = when (if (colorTheme.whiteGlass) ThemeMode.LIGHT else themeMode) {
            ThemeMode.DARK -> GeckoRuntimeSettings.COLOR_SCHEME_DARK
            ThemeMode.LIGHT -> GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            ThemeMode.SYSTEM -> GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
        }
        glassOnWebsites = glassStyle != GlassStyle.SOLID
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
            .build()
        return GeckoRuntime.create(context.applicationContext, settings).also { runtime = it }
    }
}
