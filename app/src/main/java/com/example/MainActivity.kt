package com.example

import com.example.ui.components.CopiedLinkPrompt
import com.example.ui.designsystem.styled
import com.example.ui.designsystem.themed
import com.example.ui.designsystem.LocalColorTheme
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.layout.layout
import com.example.ui.components.LinkMenu
import com.example.ui.designsystem.DarkGlassPalette
import com.example.ui.designsystem.LightGlassPalette
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.animateColorAsState
import com.example.browser.samplePageColors
import com.example.browser.PageColors
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import com.example.media.PlaybackService
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import android.util.Rational
import android.app.PictureInPictureParams
import com.example.ui.designsystem.InsideGlass
import com.example.ui.designsystem.GlassDock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import com.example.ui.designsystem.OverBlurredPage
import com.example.ui.designsystem.glassSource
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.animation.core.animateDpAsState
import android.os.Build
import com.example.ui.designsystem.LocalGlassBackdrop
import com.example.ui.designsystem.GlassBackdropState
import androidx.compose.runtime.CompositionLocalProvider
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.app.Activity
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.view.WindowInsetsControllerCompat
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import com.example.browser.BrowserOverlay
import com.example.browser.BrowserPermissions
import com.example.browser.BrowserTab
import com.example.browser.BrowserViewModel
import com.example.media.BrowserNotifications
import com.example.ui.components.BookmarksSheet
import com.example.ui.components.BrowserHomeScreen
import com.example.ui.components.BrowserMenuSheet
import com.example.ui.components.DownloadManagerSheet
import com.example.ui.components.ExtensionsSheet
import com.example.ui.components.GoatAddonStoreDialog
import com.example.ui.components.FloatingFindInPageBar
import com.example.ui.components.FloatingGlassBottomToolbar
import com.example.ui.components.HistorySheet
import com.example.ui.components.InlineAppVideoPlayer
import com.example.ui.components.MediaRadarSheet
import com.example.ui.components.SettingsSheet
import com.example.ui.components.StreamPlayerDialog
import com.example.ui.components.TabSwitcherOverlay
import com.example.ui.designsystem.LiquidGlassBackdrop
import com.example.ui.designsystem.LiquidGlassPill
import com.example.ui.designsystem.LocalGlassPalette
import com.example.ui.theme.GoatBrowserTheme
import kotlinx.coroutines.delay

private data class TelegramShareDraft(
    val url: String,
    val title: String,
    val format: String,
    val pageUrl: String
)

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels {
        val app = application as GoatBrowserApp
        BrowserViewModel.Factory(app.repository, app.preferences, app.downloadEngine)
    }

    private val accountSync by lazy { (application as GoatBrowserApp).accountSync }

    private val accountApproval = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { accountSync.sync() }

    override fun onStart() {
        super.onStart()
        // Connects by itself: asks once for permission, then keeps the backup current.
        accountSync.sync {
            if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) && accountSync.shouldAskForApproval()) {
                runCatching { accountApproval.launch(accountSync.approvalIntent()) }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The splash theme is only for the start screen.
        setTheme(R.style.Theme_GoatBrowser)
        super.onCreate(savedInstanceState)
        com.example.browser.GeckoBrowserEngine.hostActivity = java.lang.ref.WeakReference(this)
        enableEdgeToEdge()
        val telegramCallback = consumeTelegramAuthIntent(intent)
        viewModel.initialize(applicationContext, if (telegramCallback) null else intent?.dataString)
        viewModel.openOverlayFromNotification(intent?.getStringExtra(BrowserNotifications.EXTRA_OPEN_OVERLAY))
        // Not again when the activity is recreated.
        if (savedInstanceState == null) handleQuickLink(intent)

        PlaybackService.onCommand = viewModel::sendMediaCommand
        lifecycleScope.launch {
            combine(viewModel.playback, viewModel.backgroundPlay) { media, enabled -> media to enabled }
                .collect { (media, enabled) ->
                    if (media != null && enabled) {
                        PlaybackService.show(this@MainActivity, media)
                    } else {
                        PlaybackService.stop(this@MainActivity)
                    }
                }
        }
        lifecycleScope.launch {
            combine(viewModel.playback, viewModel.pipOnLeave, viewModel.uiState) { _, _, _ -> canEnterPip() }
                .distinctUntilChanged()
                .collect { allowed ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        runCatching { setPictureInPictureParams(pipParams(allowed)) }
                    }
                }
        }

        // Before the first theme is drawn or sent to websites.
        com.example.ui.designsystem.SystemColors.load(this)
        val app = applicationContext
        viewModel.customWallpaperData = { com.example.ui.designsystem.Wallpaper.customDataUrl(app) }
        viewModel.refreshTheme()

        setContent {
            val wallpaper by viewModel.wallpaper.collectAsStateWithLifecycle()
            val wallpaperVersion by viewModel.wallpaperVersion.collectAsStateWithLifecycle()
            val wallpaperColor by viewModel.wallpaperColor.collectAsStateWithLifecycle()
            val showWallpaper = viewModel.uiState.collectAsStateWithLifecycle().value.useWallpaperOnHome
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val colorTheme by viewModel.colorTheme.collectAsStateWithLifecycle()
            val glassStyle by viewModel.glassStyle.collectAsStateWithLifecycle()
            val cornerStyle by viewModel.cornerStyle.collectAsStateWithLifecycle()
            val follows by viewModel.themeFollowsWallpaper.collectAsStateWithLifecycle()
            // Read the wallpaper's colors before drawing with them.
            val wallpaperTones = remember(follows, wallpaper, wallpaperColor, wallpaperVersion) {
                if (!follows) {
                    null
                } else {
                    com.example.ui.designsystem.WallpaperTheme.update(
                        this@MainActivity, wallpaper, androidx.compose.ui.graphics.Color(wallpaperColor)
                    )
                    com.example.ui.designsystem.WallpaperTheme.accent to com.example.ui.designsystem.WallpaperTheme.dark
                }
            }
            // Websites get the same colors.
            androidx.compose.runtime.LaunchedEffect(wallpaperTones) { viewModel.refreshTheme() }
            GoatBrowserTheme(
                themeMode = when (wallpaperTones?.second) {
                    true -> com.example.ui.designsystem.ThemeMode.DARK
                    false -> com.example.ui.designsystem.ThemeMode.LIGHT
                    null -> themeMode
                },
                colorTheme = if (follows) com.example.ui.designsystem.ColorTheme.WALLPAPER else colorTheme,
                wallpaperAccent = wallpaperTones?.first,
                glassStyle = glassStyle,
                cornerStyle = cornerStyle,
                // Text has to stay readable on the chosen color.
                backgroundColor = androidx.compose.ui.graphics.Color(wallpaperColor)
                    .takeIf { showWallpaper && wallpaper == com.example.ui.designsystem.Wallpaper.COLOR }
            ) {
                CompositionLocalProvider(
                    com.example.ui.designsystem.LocalWallpaper provides wallpaper,
                    com.example.ui.designsystem.LocalWallpaperVersion provides wallpaperVersion,
                    com.example.ui.designsystem.LocalWallpaperColor provides androidx.compose.ui.graphics.Color(wallpaperColor)
                ) {
                    GoatBrowserRoot(viewModel = viewModel)
                }
            }
        }
    }

    /** Picture-in-picture only makes sense for a video that fills the screen. */
    private fun canEnterPip() = viewModel.pipOnLeave.value &&
        viewModel.uiState.value.isFullScreen &&
        // Some players never report "playing", so only a reported pause blocks it.
        viewModel.playback.value?.playing != false

    private fun pipParams(autoEnter: Boolean) = PictureInPictureParams.Builder()
        .setAspectRatio(Rational(16, 9))
        .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(autoEnter) }
        .build()

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Also on Android 12+, where some phones ignore the auto-enter flag.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && canEnterPip() && !isInPictureInPictureMode) {
            runCatching { enterPictureInPictureMode(pipParams(false)) }
        }
    }

    override fun onResume() {
        super.onResume()
        // Page dialogs attach to whichever browser window is in front.
        com.example.browser.GeckoBrowserEngine.hostActivity = java.lang.ref.WeakReference(this)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) accountSync.sync()
        // Background playback off: pause when the app is left (also when the PiP window is closed).
        if (!viewModel.backgroundPlay.value && !isChangingConfigurations) viewModel.setPlaying(false)
    }

    override fun onDestroy() {
        if (isFinishing) {
            PlaybackService.stop(this)
            PlaybackService.onCommand = null
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val telegramCallback = consumeTelegramAuthIntent(intent)
        handleQuickLink(intent)
        intent.getStringExtra(BrowserNotifications.EXTRA_OPEN_OVERLAY)?.let { overlay ->
            viewModel.openOverlayFromNotification(overlay)
        }
        if (!telegramCallback) intent.dataString?.let { url ->
            viewModel.openNewTab(url = url, isPrivate = false)
        }
    }

    /** Download or Stream chosen in the pop-up over another app. */
    private fun handleQuickLink(intent: Intent?) {
        val url = intent?.getStringExtra(QuickLinkActivity.EXTRA_LINK) ?: return
        val stream = intent.getStringExtra(QuickLinkActivity.EXTRA_LINK_ACTION) == QuickLinkActivity.ACTION_STREAM
        viewModel.handleCopiedLink(url, stream)
    }

    private fun consumeTelegramAuthIntent(intent: Intent?): Boolean {
        val uri = intent?.data ?: return false
        if (uri.scheme != "goatbrowser" || uri.host != "telegram-auth") return false
        val session = uri.getQueryParameter("session")
        if (!session.isNullOrBlank()) viewModel.completeTelegramLogin(session)
        else viewModel.handleTelegramAuthError(uri.getQueryParameter("error") ?: "authorization_cancelled")
        return true
    }
}

@Composable
fun GoatBrowserRoot(viewModel: BrowserViewModel) {
    val context = LocalContext.current
    var showGoatAddonStore by remember { mutableStateOf(false) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pageScrollY by viewModel.pageScrollY.collectAsStateWithLifecycle()
    val currentPageScrollY by androidx.compose.runtime.rememberUpdatedState(pageScrollY)
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val barAtTop by viewModel.barAtTop.collectAsStateWithLifecycle()
    val fixedAddressBar by viewModel.fixedAddressBar.collectAsStateWithLifecycle()
    val bottomBarVisible by viewModel.bottomBarVisible.collectAsStateWithLifecycle()
    val pipOnLeave by viewModel.pipOnLeave.collectAsStateWithLifecycle()
    val appOpenRequest by viewModel.appOpenRequest.collectAsStateWithLifecycle()
    val pageElement by viewModel.pageElement.collectAsStateWithLifecycle()
    val backgroundPlay by viewModel.backgroundPlay.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val closedTabs by viewModel.closedTabs.collectAsStateWithLifecycle()
    val shortcuts by viewModel.shortcuts.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val palette = LocalGlassPalette.current
    val colorTheme = LocalColorTheme.current

    val lifecycleOwner = LocalLifecycleOwner.current
    val activeTab = state.activeTab ?: BrowserTab()

    var webView by remember { mutableStateOf<android.view.View?>(null) }
    var sampled by remember(activeTab.id) { mutableStateOf<PageColors?>(null) }
    val showsWebPage = !activeTab.isHomePage && state.engineReady
    LaunchedEffect(activeTab.id, showsWebPage, webView, bottomBarVisible) {
        // The page resizes when the bar hides or returns; its new area is black until repainted.
        if (sampled != null) delay(1800L)
        while (showsWebPage) {
            delay(1500L)
            // Nothing to repaint while the app is in the background.
            // Copying pixels back from a playing video makes it stutter.
            val videoRunning = sampled != null && viewModel.playback.value?.playing == true
            if (!videoRunning && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                webView?.let { view -> samplePageColors(view)?.let { sampled = it } }
            }
        }
    }
    val pageTopColor by animateColorAsState(
        sampled?.takeIf { showsWebPage }?.let { Color(it.top) } ?: palette.backgroundBase,
        label = "page_top_color"
    )
    val pageBottomColor by animateColorAsState(
        sampled?.takeIf { showsWebPage }?.let { Color(it.bottom) } ?: palette.backgroundBase,
        label = "page_bottom_color"
    )
    // Bar text and icons follow the page brightness so they stay readable.
    val barColor = if (barAtTop) pageTopColor else pageBottomColor
    val barPalette = when {
        !showsWebPage || sampled == null -> palette
        barColor.luminance() > 0.45f -> LightGlassPalette.themed(colorTheme).styled(palette.glassStyle, palette.cornerStyle)
        else -> DarkGlassPalette.themed(colorTheme).styled(palette.glassStyle, palette.cornerStyle)
    }

    // Synchronize Android system bars with the colors of the page on screen.
    SideEffect {
        val activity = context as? Activity
        activity?.window?.let { window ->
            // Home: transparent, so the wallpaper shows through.
            window.statusBarColor = if (showsWebPage) pageTopColor.toArgb() else android.graphics.Color.TRANSPARENT
            window.navigationBarColor = if (showsWebPage) pageBottomColor.toArgb() else android.graphics.Color.TRANSPARENT
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
            WindowInsetsControllerCompat(window, window.decorView).apply {
                isAppearanceLightStatusBars = pageTopColor.luminance() > 0.45f
                isAppearanceLightNavigationBars = pageBottomColor.luminance() > 0.45f
            }
        }
    }
    val toolbarScrollOffset by animateDpAsState(
        targetValue = if (fixedAddressBar || bottomBarVisible || state.isAddressBarEditing || activeTab.isHomePage) 0.dp else 140.dp,
        // Slow, eased slide with a short pause before hiding.
        animationSpec = if (bottomBarVisible) {
            tween(durationMillis = 700, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 1200, delayMillis = 350, easing = FastOutSlowInEasing)
        },
        label = "toolbar_scroll_visibility"
    )
    val isBookmarked = remember(bookmarks, activeTab.url) { bookmarks.any { it.url == activeTab.url } }

    var isToolbarCollapsed by remember { mutableStateOf(false) }
    var toolbarInteractionNonce by remember { mutableIntStateOf(0) }
    var browserViewportSize by remember { mutableStateOf(IntSize.Zero) }
    var pullRefreshing by remember(activeTab.id) { mutableStateOf(false) }
    LaunchedEffect(pullRefreshing, activeTab.id) {
        if (pullRefreshing) {
            delay(1100L)
            pullRefreshing = false
        }
    }
    var permissionsRevision by remember { mutableIntStateOf(0) }
    var pendingPermissionCallback by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    var pendingFileCallback by remember { mutableStateOf<((List<Uri>?) -> Unit)?>(null) }
    var hasAutoPromptedPermissions by remember { mutableStateOf(false) }
    var pendingTelegramShare by remember { mutableStateOf<TelegramShareDraft?>(null) }
    val requestTelegramShare: (String, String, String, String) -> Unit = { url, title, format, pageUrl ->
        pendingTelegramShare = TelegramShareDraft(url, title, format, pageUrl)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        permissionsRevision += 1
        val cb = pendingPermissionCallback
        pendingPermissionCallback = null
        if (cb != null) {
            val allGranted = results.values.isNotEmpty() && results.values.all { it }
            val anyLocationGranted = results.entries.any { (k, v) ->
                v && (k == android.Manifest.permission.ACCESS_FINE_LOCATION || k == android.Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            val locationOnly = results.keys.all {
                it == android.Manifest.permission.ACCESS_FINE_LOCATION || it == android.Manifest.permission.ACCESS_COARSE_LOCATION
            }
            cb(if (locationOnly) anyLocationGranted else allGranted)
        } else {
            val grantedCount = results.values.count { it }
            val totalCount = results.size
            if (totalCount > 0) {
                viewModel.showToast(
                    if (grantedCount == totalCount) "All requested permissions enabled"
                    else "$grantedCount/$totalCount permissions enabled"
                )
            }
        }
    }

    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val cb = pendingFileCallback
        pendingFileCallback = null
        cb?.invoke(uri?.let { listOf(it) })
    }

    val multiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val cb = pendingFileCallback
        pendingFileCallback = null
        cb?.invoke(uris.takeIf { it.isNotEmpty() })
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        viewModel.setSystemHandlers(
            onPermissions = { permissions, callback ->
                val missing = permissions.filter { !BrowserPermissions.isGranted(context, it) }.toTypedArray()
                if (missing.isEmpty()) {
                    callback(true)
                } else {
                    pendingPermissionCallback = callback
                    permissionLauncher.launch(missing)
                }
            },
            onFileChooser = { multiple, mimeTypes, callback ->
                pendingFileCallback = callback
                val accept = mimeTypes.ifEmpty { arrayOf("*/*") }
                runCatching {
                    if (multiple) multiFileLauncher.launch(accept) else singleFileLauncher.launch(accept)
                }.onFailure {
                    pendingFileCallback = null
                    callback(null)
                }
            }
        )
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionsRevision += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.clearSystemHandlers()
        }
    }

    // Prompt once on first launch for any missing runtime browser permissions (notifications, camera, mic, location, BT)
    LaunchedEffect(Unit) {
        if (!hasAutoPromptedPermissions) {
            hasAutoPromptedPermissions = true
            val missing = BrowserPermissions.missingRuntimePermissions(context)
            if (missing.isNotEmpty()) {
                delay(1200L)
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    permissionLauncher.launch(missing)
                }
            }
        }
    }

    // Auto-hide bottom toolbar into a compact floating bubble after idle browsing on web pages
    LaunchedEffect(
        activeTab.id,
        activeTab.url,
        activeTab.isHomePage,
        activeTab.isLoading,
        state.isAddressBarEditing,
        state.overlay,
        state.findInPage.active,
        toolbarInteractionNonce
    ) {
        if (activeTab.isHomePage || state.isAddressBarEditing || state.overlay != BrowserOverlay.NONE || state.findInPage.active) {
            isToolbarCollapsed = false
        } else if (!activeTab.isLoading) {
            isToolbarCollapsed = false
            delay(8000L)
            isToolbarCollapsed = true
        }
    }

    val barHidden = !bottomBarVisible && !state.isAddressBarEditing
    val dockHeight = (if (isToolbarCollapsed) 52 else 64).dp
    // The page reaches 12dp under the dock so its rounded top corners sit over the website.
    val pageBottomInset by animateDpAsState(
        targetValue = if (state.isFullScreen || barHidden) 0.dp else dockHeight,
        animationSpec = snap(delayMillis = if (barHidden) 0 else 700),
        label = "page_bottom_inset"
    )

    pageElement?.let { target ->
        LinkMenu(
            target = target,
            onDismiss = viewModel::dismissContextMenu,
            onOpenInNewTab = { viewModel.openNewTab(url = it, isPrivate = target.isPrivate) },
            onDownloadPicture = { viewModel.downloadPicture(target) }
        )
    }

    // The icons leave by themselves if they are ignored, or with their tab.
    LaunchedEffect(appOpenRequest, activeTab.id) {
        if (appOpenRequest != null) {
            delay(15_000L)
            viewModel.dismissAppOpenRequest()
        }
    }

    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage != null) {
            delay(2500L)
            viewModel.dismissToast()
        }
    }

    BackHandler(
        enabled = state.streamPreview != null ||
            state.overlay != BrowserOverlay.NONE ||
            state.findInPage.active ||
            state.isAddressBarEditing ||
            activeTab.canGoBack ||
            !activeTab.isHomePage
    ) {
        when {
            state.streamPreview != null -> viewModel.closeStreamPreview()
            state.overlay != BrowserOverlay.NONE -> viewModel.setOverlay(BrowserOverlay.NONE)
            state.findInPage.active -> viewModel.setFindInPageActive(false)
            state.isAddressBarEditing -> viewModel.cancelEditingAddress()
            activeTab.canGoBack -> viewModel.goBack()
            !activeTab.isHomePage -> viewModel.goHome()
        }
    }

    val pageGlass = remember { GlassBackdropState() }
    val menuOpen = state.overlay != BrowserOverlay.NONE && state.overlay != BrowserOverlay.TABS
    val pageBlur by animateDpAsState(if (menuOpen) 24.dp else 0.dp, label = "page_blur")

    val statusInsets = WindowInsets.statusBars
    val navigationInsets = WindowInsets.navigationBars
    Box(
        modifier = Modifier
            .fillMaxSize()
            // Paint behind the transparent system bars in the page's own colors.
            .drawBehind {
                drawRect(pageBottomColor)
                drawRect(pageTopColor, size = Size(size.width, statusInsets.getTop(this).toFloat()))
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            // A top bar sliding away must not cross the status bar. The home wallpaper
            // is allowed to reach behind the system bars.
            .then(if (showsWebPage) Modifier.clipToBounds() else Modifier)
    ) {
        // The page itself: blurred behind an open menu, and sampled by the bottom bar.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && pageBlur > 0.dp) {
                        Modifier.blur(
                            pageBlur,
                            if (showsWebPage) BlurredEdgeTreatment.Rectangle else BlurredEdgeTreatment.Unbounded
                        )
                    } else {
                        Modifier
                    }
                )
                // Only the home screen is blurred behind the bar: doing it to a web page
                // re-blurs the whole screen on every frame and makes scrolling lag.
                .then(if (showsWebPage) Modifier else Modifier.glassSource(pageGlass))
        ) {
            if (activeTab.isHomePage || !state.engineReady) {
                LiquidGlassBackdrop(
                    isPrivate = activeTab.isPrivate,
                    useWallpaper = state.useWallpaperOnHome,
                    // Grow past the safe area so the wallpaper fills the status and navigation bars.
                    modifier = Modifier.layout { measurable, constraints ->
                        val top = statusInsets.getTop(this)
                        val bottom = navigationInsets.getBottom(this)
                        val height = constraints.maxHeight + top + bottom
                        val page = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                        layout(constraints.maxWidth, constraints.maxHeight) { page.place(0, -top) }
                    }
                ) {
                    Box(
                        // The home content itself stays clear of the system bars.
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(statusInsets.asPaddingValues())
                            // Reserve space for the fixed top toolbar so it never covers the home logo.
                            .padding(top = if (barAtTop) dockHeight + 8.dp else 0.dp)
                            .padding(navigationInsets.asPaddingValues()),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        BrowserHomeScreen(
                            isPrivate = activeTab.isPrivate,
                            searchEngine = state.searchEngine,
                            onSearchTap = viewModel::startEditingAddress
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(barColor)
                        // End the page at the glass dock so site buttons stay tappable.
                        .padding(
                            top = if (barAtTop) pageBottomInset else 0.dp,
                            bottom = if (barAtTop) 0.dp else pageBottomInset
                        )
                        .clipToBounds()
                        .onSizeChanged { browserViewportSize = it }
                        .pointerInput(activeTab.id, activeTab.isLoading, state.isFullScreen, state.overlay) {
                            if (!activeTab.isLoading && !state.isFullScreen && state.overlay == BrowserOverlay.NONE) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    var horizontal = false
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull() ?: break
                                        val dx = change.position.x - down.position.x
                                        val dy = change.position.y - down.position.y
                                        if (kotlin.math.abs(dx) > 18.dp.toPx() && kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                                            horizontal = true
                                            break
                                        }
                                        if (dy > 140.dp.toPx() && !horizontal && currentPageScrollY <= 0) {
                                            change.consume()
                                            pullRefreshing = true
                                            viewModel.reloadOrStop()
                                            break
                                        }
                                        if (!change.pressed) break
                                    }
                                }
                            }
                        }
                ) {
                    AndroidView(
                        factory = { ctx -> (viewModel.createRenderView(ctx) ?: android.view.View(ctx)).also { webView = it } },
                        update = { view -> viewModel.attachActiveTabToView(view) },
                        modifier = Modifier.fillMaxSize()
                    )
                    if (pullRefreshing) {
                        val goatMotion = rememberInfiniteTransition(label = "goat_refresh")
                        val goatTravel by goatMotion.animateFloat(
                            initialValue = -22f,
                            targetValue = 22f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "goat_running"
                        )
                        val goatBounce by goatMotion.animateFloat(
                            initialValue = -7f,
                            targetValue = 7f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "goat_bounce"
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 12.dp)
                                .offset(x = goatTravel.dp)
                                .rotate(goatBounce),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🐐", fontSize = 21.sp)
                        }
                    }
                    val inlineState = state.inlinePlayer
                    if (state.useAppVideoPlayer &&
                        inlineState != null &&
                        state.overlay == BrowserOverlay.NONE &&
                        state.streamPreview == null
                    ) {
                        InlineAppVideoPlayer(
                            pageMedia = state.activePageMedia,
                            state = inlineState,
                            containerSize = browserViewportSize,
                            isPrivate = activeTab.isPrivate,
                            onExpand = viewModel::expandInlinePlayer,
                            onDownload = { url, title, cat, fmt, pageUrl ->
                                viewModel.downloadMedia(url, title, cat, fmt, pageUrl, null)
                            },
                            onSendToTelegram = { url, title, fmt, pageUrl ->
                                requestTelegramShare(url, title, fmt, pageUrl)
                            },
                            onRestoreSitePlayer = viewModel::restoreSiteVideoPlayer,
                            onSkipAd = viewModel::skipSiteAd
                        )
                    }
                }
            }
        }

        // Address bar scrim
        AnimatedVisibility(visible = state.isAddressBarEditing, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.scrim)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = viewModel::cancelEditingAddress)
            )
        }

        // Floating Find-in-Page Bar (top) & Bottom Glass Toolbar / Auto-Hide Bubble
        CompositionLocalProvider(LocalGlassBackdrop provides pageGlass) {
            if (!state.isFullScreen && state.overlay == BrowserOverlay.NONE) {
                FloatingFindInPageBar(
                    state = state.findInPage,
                    isPrivate = activeTab.isPrivate,
                    onQueryChange = viewModel::updateFindQuery,
                    onFindPrev = { viewModel.findNext(backwards = true) },
                    onFindNext = { viewModel.findNext(backwards = false) },
                    onClose = { viewModel.setFindInPageActive(false) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = if (barAtTop) dockHeight + 8.dp else 8.dp)
                )

                CompositionLocalProvider(LocalGlassPalette provides barPalette) {
                val webPage = !activeTab.isHomePage && state.engineReady
                if (webPage && !state.isAddressBarEditing) {
                    GlassDock(
                        height = dockHeight,
                        pageColor = barColor,
                        atTop = barAtTop,
                        modifier = Modifier
                            .align(if (barAtTop) Alignment.TopCenter else Alignment.BottomCenter)
                            .offset(y = if (barAtTop) -toolbarScrollOffset else toolbarScrollOffset)
                    )
                }

                if (state.isAddressBarEditing) {
                    com.example.ui.components.AddressSuggestions(
                        query = state.addressInput,
                        isPrivate = activeTab.isPrivate,
                        onPick = { picked ->
                            toolbarInteractionNonce += 1
                            viewModel.navigateFromInput(picked)
                        },
                        // Next to the address bar, on the side away from the screen edge.
                        modifier = Modifier
                            .align(if (barAtTop) Alignment.TopCenter else Alignment.BottomCenter)
                            .imePadding()
                            .padding(top = if (barAtTop) 76.dp else 0.dp, bottom = if (barAtTop) 0.dp else 76.dp),
                    )
                }

                InsideGlass(webPage && !state.isAddressBarEditing) {
                FloatingGlassBottomToolbar(
                    tab = activeTab,
                    tabCount = state.activeTabCountInMode,
                    mediaCount = state.activePageMedia.size,
                    isEditing = state.isAddressBarEditing,
                    inputValue = state.addressInput,
                    searchEngine = state.searchEngine,
                    trackingProtectionEnabled = state.trackingProtectionEnabled,
                    collapsed = isToolbarCollapsed,
                    openWith = appOpenRequest,
                    onDismissOpenWith = viewModel::dismissAppOpenRequest,
                    onStartEditing = {
                        isToolbarCollapsed = false
                        toolbarInteractionNonce += 1
                        viewModel.startEditingAddress()
                    },
                    onInputChange = viewModel::updateAddressInput,
                    onSubmit = { query ->
                        toolbarInteractionNonce += 1
                        viewModel.navigateFromInput(query)
                    },
                    onCancelEditing = {
                        toolbarInteractionNonce += 1
                        viewModel.cancelEditingAddress()
                    },
                    onReloadOrStop = {
                        toolbarInteractionNonce += 1
                        viewModel.reloadOrStop()
                    },
                    onOpenMediaRadar = {
                        isToolbarCollapsed = false
                        toolbarInteractionNonce += 1
                        viewModel.setOverlay(BrowserOverlay.MEDIA)
                    },
                    onHome = {
                        isToolbarCollapsed = false
                        toolbarInteractionNonce += 1
                        viewModel.goHome()
                    },
                    onOpenTabs = {
                        isToolbarCollapsed = false
                        viewModel.setOverlay(BrowserOverlay.TABS)
                    },
                    onOpenMenu = {
                        isToolbarCollapsed = false
                        viewModel.setOverlay(BrowserOverlay.MENU)
                    },
                    onExpandBubble = {
                        isToolbarCollapsed = false
                        toolbarInteractionNonce += 1
                    },
                    onCollapseToBubble = {
                        isToolbarCollapsed = true
                    },
                    modifier = Modifier
                        .align(if (barAtTop) Alignment.TopCenter else Alignment.BottomCenter)
                        // Scrolled away or not, the bar comes back while it offers apps.
                        .offset(y = when {
                            appOpenRequest != null -> 0.dp
                            barAtTop -> -toolbarScrollOffset
                            else -> toolbarScrollOffset
                        })
                )
                }
                }
            }
        }

        // Modal Sheet Scrim
        val showSheetScrim = menuOpen
        AnimatedVisibility(visible = showSheetScrim, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.scrim)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        viewModel.setOverlay(BrowserOverlay.NONE)
                    }
            )
        }

        // Modal Sheets
        AnimatedVisibility(
            visible = showSheetScrim,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
        ) {
            OverBlurredPage {
                when (state.overlay) {
                    BrowserOverlay.MENU -> BrowserMenuSheet(
                        activeTab = activeTab,
                        isBookmarked = isBookmarked,
                        mediaCount = state.activePageMedia.size,
                        downloadsCount = downloads.size,
                        onNewTab = { viewModel.openNewTab(isPrivate = false) },
                        onNewPrivateTab = { viewModel.openNewTab(isPrivate = true) },
                        onToggleBookmark = { viewModel.toggleCurrentBookmark(); viewModel.setOverlay(BrowserOverlay.NONE) },
                        onToggleDesktopMode = { viewModel.toggleDesktopMode(); viewModel.setOverlay(BrowserOverlay.NONE) },
                        siteBlocking = if (state.trackingProtectionEnabled) viewModel.siteBlockingOn() else null,
                        onToggleSiteBlocking = { viewModel.toggleSiteBlocking(); viewModel.setOverlay(BrowserOverlay.NONE) },
                        onFindInPage = { viewModel.setFindInPageActive(true) },
                        onCopyUrl = { copyTextToClipboard(context, activeTab.url); viewModel.showToast("Link copied"); viewModel.setOverlay(BrowserOverlay.NONE) },
                        onShareUrl = { shareUrl(context, activeTab.title, activeTab.url); viewModel.setOverlay(BrowserOverlay.NONE) },
                        onOpenMediaRadar = { viewModel.setOverlay(BrowserOverlay.MEDIA) },
                        onOpenDownloads = { viewModel.setOverlay(BrowserOverlay.DOWNLOADS) },
                        onOpenBookmarks = { viewModel.setOverlay(BrowserOverlay.BOOKMARKS) },
                        onOpenHistory = { viewModel.setOverlay(BrowserOverlay.HISTORY) },
                        onOpenExtensions = { viewModel.setOverlay(BrowserOverlay.EXTENSIONS) },
                        onOpenSettings = { viewModel.setOverlay(BrowserOverlay.SETTINGS) },
                        onOpenAccount = { viewModel.setOverlay(BrowserOverlay.ACCOUNT) },
                        onReaderMode = { viewModel.toggleReader(); viewModel.setOverlay(BrowserOverlay.NONE) },
                        onTranslate = { viewModel.translatePage(); viewModel.setOverlay(BrowserOverlay.NONE) },
                        onSavePdf = { viewModel.exportPage(context, print = false); viewModel.setOverlay(BrowserOverlay.NONE) },
                        onPrint = { viewModel.exportPage(context, print = true); viewModel.setOverlay(BrowserOverlay.NONE) },
                        onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) },
                        adBlockerOn = state.extensions.any { it.id == "uBlock0@raymondhill.net" && it.enabled },
                        onToggleAdBlocker = { viewModel.toggleAdBlocker(); viewModel.setOverlay(BrowserOverlay.NONE) },
                        onAddShortcut = { viewModel.addToHomeScreen(context, asApp = false); viewModel.setOverlay(BrowserOverlay.NONE) },
                        onInstallApp = { viewModel.addToHomeScreen(context, asApp = true); viewModel.setOverlay(BrowserOverlay.NONE) }
                    )

                    BrowserOverlay.MEDIA -> MediaRadarSheet(
                        pageItems = state.activePageMedia,
                        allItems = state.detectedMedia,
                        radarConnected = state.radarConnected,
                        radarDiagnostic = state.radarDiagnostic,
                        probingHlsId = state.probingHlsId,
                        defaultSubtitleFormat = state.defaultSubtitleFormat,
                        isPrivate = activeTab.isPrivate,
                        onRescan = viewModel::rescanMedia,
                        onClearAll = viewModel::clearDetectedMedia,
                        onDownload = { url, title, cat, fmt, pageUrl, conv ->
                            viewModel.downloadMedia(url, title, cat, fmt, pageUrl, conv)
                        },
                        onPreview = { url, title, fmt, pageUrl, cat ->
                            viewModel.openStreamPreview(url, title, fmt, pageUrl, cat, showDownloadAction = true)
                        },
                        onSendToTelegram = { url, title, fmt, pageUrl ->
                            // Media Radar can retain a stale site homepage URL (notably
                            // YouTube's / after its SPA player changes). Prefer the actual
                            // foreground tab URL when it points to a content route.
                            fun isContentPage(raw: String): Boolean {
                                if (!raw.startsWith("http://", true) && !raw.startsWith("https://", true)) return false
                                val uri = runCatching { android.net.Uri.parse(raw) }.getOrNull() ?: return false
                                val pathPart = uri.path.orEmpty()
                                return pathPart.isNotBlank() && pathPart != "/" ||
                                    !uri.getQueryParameterNames().isEmpty()
                            }
                            val actualPageUrl = when {
                                isContentPage(activeTab.url) -> activeTab.url
                                isContentPage(pageUrl) -> pageUrl
                                else -> ""
                            }
                            requestTelegramShare(url, title, fmt, actualPageUrl)
                        },
                        onTestManualUrl = viewModel::previewManualUrl,
                        onDownloadAllSubtitles = viewModel::downloadAllSubtitles,
                        onProbeHls = viewModel::probeHlsForItem,
                        onAddManualUrl = viewModel::addManualDownloadUrl,
                        onCopyUrl = { url -> copyTextToClipboard(context, url); viewModel.showToast("Media link copied") },
                        onShareUrl = { title, url -> shareUrl(context, title, url) },
                        onOpenDownloads = { viewModel.setOverlay(BrowserOverlay.DOWNLOADS) },
                        onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
                    )

                    BrowserOverlay.DOWNLOADS -> DownloadManagerSheet(
                        downloads = downloads,
                        isPrivate = activeTab.isPrivate,
                        onAddManualUrl = viewModel::addManualDownloadUrl,
                        onTestManualUrl = viewModel::previewManualUrl,
                        onStreamPreview = viewModel::previewDownload,
                        onSendToTelegram = { item ->
                            requestTelegramShare(item.url, item.fileName, item.format, item.pageUrl)
                        },
                        onPause = viewModel::pauseDownload,
                        onResumeOrRetry = viewModel::resumeOrRetryDownload,
                        onCancel = viewModel::cancelDownload,
                        onDelete = viewModel::deleteDownload,
                        onClearHistory = viewModel::clearDownloadHistory,
                        onRename = viewModel::renameDownload,
                        onOpen = viewModel::openDownload,
                        onShare = viewModel::shareDownload,
                        onCopyUrl = { url -> copyTextToClipboard(context, url); viewModel.showToast("Source URL copied") },
                        onExtractAudio = viewModel::extractAudio,
                        onConvertSubtitle = viewModel::convertSubtitle,
                        onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
                    )

                    BrowserOverlay.BOOKMARKS -> BookmarksSheet(
                        bookmarks = bookmarks,
                        isPrivate = activeTab.isPrivate,
                        onOpenUrl = { url -> viewModel.navigateTab(activeTab.id, url) },
                        onSaveBookmark = viewModel::saveBookmark,
                        onDelete = viewModel::deleteBookmark,
                        onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
                    )

                    BrowserOverlay.HISTORY -> HistorySheet(
                        history = history,
                        closedTabs = closedTabs,
                        isPrivate = activeTab.isPrivate,
                        onOpenUrl = { url -> viewModel.navigateTab(activeTab.id, url) },
                        onRestoreClosedTab = viewModel::restoreClosedTab,
                        onDelete = viewModel::deleteHistoryEntry,
                        onClearAll = viewModel::clearHistory,
                        onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
                    )

                    BrowserOverlay.ACCOUNT -> com.example.ui.components.GoatAccountSheet(
                        isPrivate = activeTab.isPrivate,
                        onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) },
                    )

                    BrowserOverlay.EXTENSIONS -> ExtensionsSheet(
                        extensions = state.extensions,
                        addonResults = state.addonSearchResults,
                        addonSearchLoading = state.addonSearchLoading,
                        addonSearchError = state.addonSearchError,
                        isPrivate = activeTab.isPrivate,
                        onToggleExtension = viewModel::toggleExtension,
                        onInstallFromUrl = viewModel::installExtensionFromUrl,
                        onSearchAddons = viewModel::searchMozillaAddons,
                        onInstallAddon = viewModel::installMozillaAddon,
                        onUninstallExtension = viewModel::uninstallExtension,
                        onOpenExtensionOptions = viewModel::openExtensionOptions,
                        onOpenExtensionPopup = viewModel::openExtensionPopup,
                        onSetPrivateAccess = viewModel::setExtensionPrivateAccess,
                        onUpdatePermissions = viewModel::updateExtensionPermissions,
                        onOpenStore = { showGoatAddonStore = true },
                        onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
                    )

                    BrowserOverlay.SETTINGS -> SettingsSheet(
                        themeMode = themeMode,
                        searchEngine = state.searchEngine,
                        trackingProtectionEnabled = state.trackingProtectionEnabled,
                        blockThirdPartyCookies = state.blockThirdPartyCookies,
                        javaScriptEnabled = state.javaScriptEnabled,
                        showClockOnHome = state.showClockOnHome,
                        showRecentOnHome = state.showRecentOnHome,
                        useWallpaperOnHome = state.useWallpaperOnHome,
                        mediaRadarEnabled = state.mediaRadarEnabled,
                        mediaAutoBadge = state.mediaAutoBadge,
                        useAppVideoPlayer = state.useAppVideoPlayer,
                        barAtTop = barAtTop,
                        fixedAddressBar = fixedAddressBar,
                        defaultVideoQuality = state.defaultVideoQuality,
                        defaultSubtitleFormat = state.defaultSubtitleFormat,
                        engineVersionLabel = viewModel.engineVersionLabel,
                        engineReady = state.engineReady,
                        isPrivate = activeTab.isPrivate,
                        permissionStatuses = remember(permissionsRevision) { BrowserPermissions.statusList(context) },
                        telegramState = state.telegram,
                        onLinkTelegram = {
                            viewModel.ensureTelegramPairingDeepLink { deepLink ->
                                openExternalTelegramLink(context, deepLink) { msg ->
                                    viewModel.showToast(msg)
                                }
                            }
                        },
                        onVerifyTelegram = viewModel::verifyTelegramLink,
                        onRefreshTelegramAdmin = viewModel::refreshTelegramAdminStatus,
                        onSendTelegramTest = viewModel::sendTelegramTestPing,
                        onUnlinkTelegram = viewModel::unlinkTelegram,
                        onRequestPermissionGroup = { perms ->
                            if (perms.isNotEmpty()) {
                                pendingPermissionCallback = null
                                permissionLauncher.launch(perms.toTypedArray())
                            }
                        },
                        onGrantAllPermissions = {
                            val missing = BrowserPermissions.missingRuntimePermissions(context)
                            if (missing.isEmpty()) {
                                viewModel.showToast("All browser permissions are already enabled")
                            } else {
                                pendingPermissionCallback = null
                                permissionLauncher.launch(missing)
                            }
                        },
                        onOpenAppSettings = { BrowserPermissions.openAppPermissionSettings(context) },
                        onSendTestNotification = {
                            if (BrowserNotifications.hasNotificationPermission(context)) {
                                BrowserNotifications.sendTestPopupNotification(context)
                                viewModel.showToast("Test pop-up notification sent")
                            } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                pendingPermissionCallback = { granted ->
                                    if (granted) {
                                        BrowserNotifications.sendTestPopupNotification(context)
                                        viewModel.showToast("Test pop-up notification sent")
                                    }
                                }
                                permissionLauncher.launch(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS))
                            }
                        },
                        onSetThemeMode = viewModel::setThemeMode,
                        colorTheme = colorTheme,
                        onSetColorTheme = viewModel::setColorTheme,
                        onSetGlassStyle = viewModel::setGlassStyle,
                        onSetCornerStyle = viewModel::setCornerStyle,
                        onSetWallpaper = viewModel::setWallpaper,
                        themeFollowsWallpaper = viewModel.themeFollowsWallpaper.collectAsStateWithLifecycle().value,
                        onSetThemeFollowsWallpaper = viewModel::setThemeFollowsWallpaper,
                        onSetWallpaperColor = viewModel::setWallpaperColor,
                        onPickWallpaper = { viewModel.setCustomWallpaper(context, it) },
                        wallpaperOnSites = viewModel.wallpaperOnSites.collectAsStateWithLifecycle().value,
                        onSetWallpaperOnSites = viewModel::setWallpaperOnSites,
                        onSetSearchEngine = viewModel::setSearchEngine,
                        onSetTrackingProtection = viewModel::setTrackingProtection,
                        onSetBlockThirdPartyCookies = viewModel::setBlockThirdPartyCookies,
                        onSetJavaScriptEnabled = viewModel::setJavaScriptEnabled,
                        onSetShowClock = viewModel::setShowClockOnHome,
                        onSetShowRecent = viewModel::setShowRecentOnHome,
                        onSetUseWallpaper = viewModel::setUseWallpaperOnHome,
                        onSetMediaRadarEnabled = viewModel::setMediaRadarEnabled,
                        onSetMediaAutoBadge = viewModel::setMediaAutoBadge,
                        onSetUseAppVideoPlayer = viewModel::setUseAppVideoPlayer,
                        onSetBarAtTop = viewModel::setBarAtTop,
                        onSetFixedAddressBar = viewModel::setFixedAddressBar,
                        pipOnLeave = pipOnLeave,
                        backgroundPlay = backgroundPlay,
                        onSetPipOnLeave = { enabled ->
                            viewModel.setPipOnLeave(enabled)
                            if (enabled && !isPipAllowed(context)) {
                                viewModel.showToast("Allow Picture-in-Picture for this app")
                                openPipSettings(context)
                            }
                        },
                        onSetBackgroundPlay = viewModel::setBackgroundPlay,
                        onSetDefaultVideoQuality = viewModel::setDefaultVideoQuality,
                        onSetDefaultSubtitleFormat = viewModel::setDefaultSubtitleFormat,
                        onClearBrowsingData = viewModel::clearAllBrowsingData,
                        onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
                    )

                    else -> Unit
                }
            }
        }

        // Tab Switcher
        AnimatedVisibility(
            visible = state.overlay == BrowserOverlay.TABS,
            enter = fadeIn() + slideInVertically { it / 6 },
            exit = fadeOut() + slideOutVertically { it / 6 }
        ) {
            TabSwitcherOverlay(
                normalTabs = state.normalTabs,
                privateTabs = state.privateTabs,
                activeTabId = state.activeTabId,
                showingPrivate = state.showPrivateTabsInSwitcher,
                onToggleMode = viewModel::setSwitcherPrivateMode,
                onSelectTab = viewModel::selectTab,
                onCloseTab = viewModel::closeTab,
                onCloseAllPrivate = viewModel::closeAllPrivateTabs,
                onCloseAllTabs = viewModel::closeAllNormalTabs,
                onNewTab = { isPrivate -> viewModel.openNewTab(isPrivate = isPrivate) },
                onDismiss = { viewModel.setOverlay(BrowserOverlay.NONE) }
            )
        }

        // In-App Stream Preview & Link Tester Player
        AnimatedVisibility(
            visible = state.streamPreview != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            state.streamPreview?.let { previewRequest ->
                StreamPlayerDialog(
                    request = previewRequest,
                    isPrivate = activeTab.isPrivate,
                    onDownload = { url, title, cat, fmt, pageUrl ->
                        viewModel.downloadMedia(url, title, cat, fmt, pageUrl, null)
                    },
                    onSendToTelegram = { url, title, fmt, pageUrl ->
                        requestTelegramShare(url, title, fmt, pageUrl)
                    },
                    onCopyUrl = { url ->
                        copyTextToClipboard(context, url)
                        viewModel.showToast("Media link copied")
                    },
                    onDismiss = viewModel::closeStreamPreview
                )
            }
        }

        CopiedLinkPrompt(
            onDownload = { viewModel.handleCopiedLink(it, stream = false) },
            onStream = { viewModel.handleCopiedLink(it, stream = true) },
            onSendToBot = { url, hashtag -> viewModel.sendLinkToTelegramBot(url = url, pageUrl = url, contentType = hashtag) }
        )

        // Keep the add-on catalog in a dedicated in-app dialog, never a browser tab.
        if (showGoatAddonStore) {
            GoatAddonStoreDialog(
                onDismiss = { showGoatAddonStore = false },
                onXpiDownload = { url -> viewModel.installExtensionFromUrl(url) }
            )
        }

        pendingTelegramShare?.let { draft ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pendingTelegramShare = null },
                title = { Text("Choose Telegram category") },
                text = {
                    androidx.compose.foundation.layout.Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Select a category for this video.")
                        listOf(
                            "Music" to "#music",
                            "VOD" to "#vod",
                            "Short drama" to "#shortdrama",
                            "Series short drama" to "#seriesshortdrama"
                        ).forEach { (label, hashtag) ->
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    pendingTelegramShare = null
                                    viewModel.sendLinkToTelegramBot(
                                        url = draft.url,
                                        title = draft.title,
                                        formatLabel = draft.format,
                                        pageUrl = draft.pageUrl,
                                        contentType = hashtag
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(label, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { pendingTelegramShare = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Floating Toast
        AnimatedVisibility(
            visible = state.toastMessage != null,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter).padding(top = if (barAtTop) 80.dp else 74.dp)
        ) {
            state.toastMessage?.let { message ->
                LiquidGlassPill(
                    elevated = true,
                    accented = true,
                    isPrivate = activeTab.isPrivate,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(message, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                }
            }
        }
    }
}

/** Picture-in-picture has no permission popup; the user can only switch it in system settings. */
private fun isPipAllowed(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
    val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? android.app.AppOpsManager ?: return true
    @Suppress("DEPRECATION")
    val mode = ops.checkOpNoThrow(
        android.app.AppOpsManager.OPSTR_PICTURE_IN_PICTURE,
        android.os.Process.myUid(),
        context.packageName
    )
    return mode == android.app.AppOpsManager.MODE_ALLOWED
}

private fun openPipSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent("android.settings.PICTURE_IN_PICTURE_SETTINGS", Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.onFailure { BrowserPermissions.openAppPermissionSettings(context) }
}

private fun copyTextToClipboard(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText("Goat Browser", text))
}

private fun shareUrl(context: Context, title: String, url: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, url)
    }
    context.startActivity(Intent.createChooser(intent, "Share link"))
}

private fun openExternalTelegramLink(context: Context, deepLink: String, onMessage: (String) -> Unit) {
    val uri = Uri.parse(deepLink)
    runCatching {
        // Do not open the OAuth URL inside Goat Browser's own Gecko tab.
        // When Goat is the default browser, ACTION_VIEW would route the HTTPS
        // callback back into this browser and can swallow the custom-scheme return.
        val others = context.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.invalid/")), android.content.pm.PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }
            .filter { it != context.packageName }
        val customTabsPackage = CustomTabsClient.getPackageName(context, null)?.takeIf { it != context.packageName }
            ?: CustomTabsClient.getPackageName(context, others, true)?.takeIf { it != context.packageName }
        if (!customTabsPackage.isNullOrBlank()) {
            val customTab = CustomTabsIntent.Builder().build()
            customTab.intent.setPackage(customTabsPackage)
            customTab.launchUrl(context, uri)
            onMessage("Finish Telegram sign-in in the secure browser tab, then return to Goat Browser")
        } else {
            val externalIntent = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
            val chooser = Intent.createChooser(externalIntent, "Open Telegram sign-in in an external browser")
                .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(android.content.ComponentName(context, LinkTabActivity::class.java)))
            context.startActivity(chooser)
            onMessage("Choose Chrome or another external browser to finish Telegram sign-in")
        }
    }.onFailure {
        copyTextToClipboard(context, deepLink)
        onMessage("Could not open an external sign-in tab — pairing link copied")
    }
}
