package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import androidx.core.graphics.ColorUtils
import android.widget.ImageView
import android.widget.ImageButton
import android.util.TypedValue
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.util.Rational
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import com.example.browser.AppOpenRequest
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.example.browser.ExternalApps
import com.example.browser.GoatRuntime
import com.example.browser.HomeShortcuts
import com.example.browser.SearchEngineBlocker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebResponse

/**
 * A light "custom tab" for links tapped in other apps: close, domain, share and a small menu.
 * The full browser only opens if asked for from the menu (or for a download).
 */
open class LinkTabActivity : ComponentActivity() {

    /** True for installed web apps: the bar only shows after leaving the app's site. */
    protected open val standalone = false
    private var startUrl = ""
    private var manifest: JSONObject? = null

    private var runtime: GeckoRuntime? = null
    private var session: GeckoSession? = null
    private var currentUrl = ""
    private var pageTitle = ""
    private var canGoBack = false
    private var canGoForward = false
    private var fullScreen = false

    private lateinit var header: LinearLayout
    private lateinit var domain: TextView
    private lateinit var title: TextView
    private lateinit var root: LinearLayout
    private val buttons = mutableListOf<ImageButton>()
    private lateinit var progress: ProgressBar
    private lateinit var geckoView: GeckoView

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            when {
                fullScreen -> session?.exitFullScreen()
                canGoBack -> session?.goBack()
                else -> finish()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        com.example.browser.GeckoBrowserEngine.hostActivity = java.lang.ref.WeakReference(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = savedInstanceState?.getString(KEY_URL) ?: intent?.dataString
        if (url.isNullOrBlank()) {
            finish()
            return
        }
        currentUrl = url
        startUrl = intent?.dataString ?: url
        buildLayout()
        onBackPressedDispatcher.addCallback(this, backCallback)

        lifecycleScope.launch {
            val prefs = (application as GoatBrowserApp).preferences.stateFlow.first()
            GoatRuntime.setTheme(prefs.themeMode, prefs.glassStyle, prefs.colorTheme)
            val engine = runCatching {
                GoatRuntime.get(applicationContext, prefs.javaScriptEnabled, prefs.trackingProtectionEnabled)
            }.getOrElse {
                openInBrowser()
                return@launch
            }
            runtime = engine
            openSession(engine, prefs.trackingProtectionEnabled, SearchEngineBlocker.redirectIfBlocked(currentUrl) ?: currentUrl)
        }
    }

    /** Another link arrived while this tab is on top. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val url = intent.dataString ?: return
        // Tapping the icon of a running web app must not reload it.
        if (standalone && url == startUrl) return
        currentUrl = url
        pageTitle = ""
        showTitle()
        applyColors()
        session?.loadUri(SearchEngineBlocker.redirectIfBlocked(url) ?: url)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_URL, currentUrl)
    }

    override fun onStart() {
        super.onStart()
        session?.setActive(true)
    }

    override fun onStop() {
        session?.setActive(false)
        super.onStop()
    }

    override fun onDestroy() {
        if (session != null) geckoView.releaseSession()
        session?.close()
        session = null
        super.onDestroy()
    }

    private fun openSession(engine: GeckoRuntime, trackingProtection: Boolean, url: String) {
        val tab = GeckoSession()
        tab.settings.useTrackingProtection = trackingProtection
        tab.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                if (url.isNullOrBlank() || url == "about:blank") return
                currentUrl = url
                domain.text = hostOf(url)
                updateHeader()
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                this@LinkTabActivity.canGoBack = canGoBack
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                this@LinkTabActivity.canGoForward = canGoForward
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny>? {
                val target = request.uri
                SearchEngineBlocker.redirectIfBlocked(target)?.let {
                    session.loadUri(it)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                if (ExternalApps.isExternalScheme(target)) {
                    ExternalApps.schemeRequest(this@LinkTabActivity, target) { session.loadUri(it) }
                        ?.let { showOpenWith(it) }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            // Links that want a new window stay in this tab.
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                session.loadUri(uri)
                return null
            }
        }
        tab.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                manifest = null
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                this@LinkTabActivity.progress.progress = progress
                this@LinkTabActivity.progress.visibility = if (progress in 1..99) View.VISIBLE else View.INVISIBLE
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                val visited = currentUrl
                if (!success || !visited.startsWith("http")) return
                val repository = (application as GoatBrowserApp).repository
                lifecycleScope.launch {
                    repository.recordHistory(pageTitle.ifBlank { Uri.parse(visited).host ?: visited }, visited)
                }
            }
        }
        tab.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                pageTitle = title.orEmpty()
                showTitle()
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                this@LinkTabActivity.fullScreen = fullScreen
                updateHeader()
            }

            override fun onWebAppManifest(session: GeckoSession, manifest: JSONObject) {
                this@LinkTabActivity.manifest = manifest
            }

            // Downloads are handled by the full browser.
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                runCatching { response.body?.close() }
                openInBrowser(response.uri)
            }

            override fun onCrash(session: GeckoSession) = reopen(session)

            override fun onKill(session: GeckoSession) = reopen(session)

            private fun reopen(session: GeckoSession) {
                runtime?.let { if (!session.isOpen) session.open(it) }
                session.loadUri(currentUrl)
            }
        }
        tab.open(engine)
        geckoView.setSession(tab)
        session = tab
        tab.loadUri(url)
    }

    private var openWithBar: View? = null

    /** Icons of the apps that can take the link, in a strip under the toolbar. */
    private fun showOpenWith(request: AppOpenRequest) {
        openWithBar?.let { root.removeView(it) }
        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor((header.background as? ColorDrawable)?.color ?: Color.DKGRAY)
        }
        fun dismiss() {
            root.removeView(strip)
            openWithBar = null
        }
        fun button(image: Drawable?, label: String, onClick: () -> Unit) = ImageButton(this).apply {
            setImageDrawable(image)
            contentDescription = label
            background = null
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
            setOnClickListener { onClick() }
        }
        request.apps.take(6).forEach { app ->
            strip.addView(button(app.icon ?: getDrawable(R.drawable.ic_tab_share), app.name) { dismiss(); app.open() })
        }
        strip.addView(button(getDrawable(R.drawable.ic_tab_close), "Stay here") { dismiss() })
        root.addView(strip, 1, LinearLayout.LayoutParams(MATCH_PARENT, dp(52)))
        openWithBar = strip
    }

    private fun openInBrowser(url: String = currentUrl) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }

    private fun showMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, MENU_OPEN, 0, "Open in Goat Browser")
            menu.add(0, MENU_RELOAD, 1, "Reload")
            if (canGoForward) menu.add(0, MENU_FORWARD, 2, "Forward")
            menu.add(0, MENU_COPY, 3, "Copy link")
            menu.add(0, MENU_SHORTCUT, 4, "Add shortcut to home screen")
            menu.add(0, MENU_INSTALL, 5, "Install app")
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_OPEN -> openInBrowser()
                    MENU_RELOAD -> session?.reload()
                    MENU_FORWARD -> session?.goForward()
                    MENU_SHORTCUT -> pinToHome(asApp = false)
                    MENU_INSTALL -> pinToHome(asApp = true)
                    MENU_COPY -> {
                        getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("Goat Browser", currentUrl))
                        Toast.makeText(this@LinkTabActivity, "Link copied", Toast.LENGTH_SHORT).show()
                    }
                }
                true
            }
            show()
        }
    }

    private fun pinToHome(asApp: Boolean) {
        lifecycleScope.launch {
            if (!HomeShortcuts.add(applicationContext, currentUrl, pageTitle, manifest, asApp)) {
                Toast.makeText(this@LinkTabActivity, "Your home screen doesn't allow adding shortcuts", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun updateHeader() {
        val inApp = standalone && hostOf(currentUrl) == hostOf(startUrl)
        header.visibility = if (fullScreen || inApp || isInPictureInPictureMode) View.GONE else View.VISIBLE
    }

    /** Shrinks the tab to a small floating window over the other app; tapping it brings it back. */
    private fun minimize() {
        val params = PictureInPictureParams.Builder().setAspectRatio(Rational(3, 4)).build()
        val minimized = runCatching { enterPictureInPictureMode(params) }.getOrDefault(false)
        if (!minimized) {
            Toast.makeText(this, "Allow picture-in-picture for Goat Browser to minimize", Toast.LENGTH_LONG).show()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        updateHeader()
        // Leaving the floating window while stopped means it was swiped away or closed.
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            finishAndRemoveTask()
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun headerButton(icon: Int, label: String, onClick: (View) -> Unit) = ImageButton(this).apply {
        setImageResource(icon)
        contentDescription = label
        scaleType = ImageView.ScaleType.CENTER
        val ripple = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)
        setBackgroundResource(ripple.resourceId)
        setOnClickListener(onClick)
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        buttons.add(this)
    }

    private fun hostOf(url: String) = Uri.parse(url).host?.removePrefix("www.") ?: url

    private fun showTitle() {
        title.text = pageTitle
        title.visibility = if (pageTitle.isBlank()) View.GONE else View.VISIBLE
    }

    /** Takes the toolbar color of the app that sent the link (Telegram and others pass it). */
    private fun applyColors() {
        val bar = 0xFF000000.toInt() or intent.getIntExtra(CustomTabsIntent.EXTRA_TOOLBAR_COLOR, DEFAULT_BAR)
        val light = ColorUtils.calculateLuminance(bar) > 0.5
        val content = if (light) Color.parseColor("#1F1F1F") else Color.WHITE
        root.setBackgroundColor(bar)
        title.setTextColor(content)
        domain.setTextColor(ColorUtils.setAlphaComponent(content, 180))
        buttons.forEach { it.imageTintList = ColorStateList.valueOf(content) }
        progress.progressTintList = ColorStateList.valueOf(content)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }

    private fun titleLine(size: Float) = TextView(this).apply {
        textSize = size
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun buildLayout() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
        }

        title = titleLine(16f).apply {
            typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
        }
        domain = titleLine(13f).apply { text = hostOf(currentUrl) }
        val address = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
            addView(title)
            addView(domain)
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        }
        header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), 0)
            addView(headerButton(R.drawable.ic_tab_close, "Close") { finish() })
            addView(headerButton(R.drawable.ic_tab_minimize, "Minimize") { minimize() })
            addView(address)
            addView(headerButton(R.drawable.ic_tab_share, "Share") {
                ExternalApps.share(this@LinkTabActivity, pageTitle, null, currentUrl)
            })
            addView(headerButton(R.drawable.ic_tab_more, "More") { showMenu(it) })
        }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.INVISIBLE
        }
        geckoView = GeckoView(this)

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(header, LinearLayout.LayoutParams(MATCH_PARENT, dp(56)))
            addView(
                FrameLayout(this@LinkTabActivity).apply {
                    addView(geckoView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                    addView(progress, FrameLayout.LayoutParams(MATCH_PARENT, dp(3), Gravity.TOP))
                },
                LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)
            )
        }
        // Keep the header below the status bar and the page above the keyboard and navigation bar.
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(root)
        applyColors()
        updateHeader()
    }

    private companion object {
        const val KEY_URL = "url"
        val DEFAULT_BAR = 0xFF1F1F23.toInt()
        const val MENU_OPEN = 1
        const val MENU_RELOAD = 2
        const val MENU_FORWARD = 3
        const val MENU_COPY = 4
        const val MENU_SHORTCUT = 5
        const val MENU_INSTALL = 6
    }
}
