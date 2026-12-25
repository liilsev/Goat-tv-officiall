package com.example.browser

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
            .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM)
            .build()
        return GeckoRuntime.create(context.applicationContext, settings).also { runtime = it }
    }
}
