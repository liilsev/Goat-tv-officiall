package com.example.ui.components

import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.example.browser.AppOpenRequest
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.browser.BrowserTab
import com.example.browser.FindInPageState
import com.example.browser.SearchEngine
import com.example.ui.designsystem.GlassShapes
import com.example.ui.designsystem.LiquidGlassIconButton
import com.example.ui.designsystem.LiquidGlassPill
import com.example.ui.designsystem.LocalGlassPalette

private enum class BottomBarMode {
    BUBBLE,
    TOOLBAR,
    EDITING,
    OPEN_WITH
}

/**
 * Floating Liquid Glass bottom navigation toolbar with an embedded Search / Address bar
 * (replacing Back/Forward buttons), internal loading progress fill inside the search bar,
 * and automatic collapse into a compact floating glass bubble when idle on web pages.
 * Never displays the Goat Search URL inside the search bar.
 */
@Composable
fun FloatingGlassBottomToolbar(
    tab: BrowserTab,
    tabCount: Int,
    mediaCount: Int = 0,
    isEditing: Boolean,
    inputValue: String,
    searchEngine: SearchEngine,
    trackingProtectionEnabled: Boolean,
    collapsed: Boolean,
    onStartEditing: () -> Unit,
    onInputChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onCancelEditing: () -> Unit,
    onReloadOrStop: () -> Unit,
    onOpenMediaRadar: () -> Unit = {},
    onHome: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenMenu: () -> Unit,
    onExpandBubble: () -> Unit,
    onCollapseToBubble: () -> Unit,
    modifier: Modifier = Modifier,
    openWith: AppOpenRequest? = null,
    onDismissOpenWith: () -> Unit = {},
) {
    val mode = when {
        openWith != null && !isEditing -> BottomBarMode.OPEN_WITH
        isEditing -> BottomBarMode.EDITING
        collapsed && !tab.isHomePage -> BottomBarMode.BUBBLE
        else -> BottomBarMode.TOOLBAR
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = mode,
            transitionSpec = {
                (fadeIn(tween(450, delayMillis = 90)) + scaleIn(tween(450), initialScale = 0.92f) +
                    slideInVertically(tween(450)) { it / 5 }) togetherWith
                    (fadeOut(tween(300)) + scaleOut(tween(450), targetScale = 0.92f) +
                        slideOutVertically(tween(450)) { it / 5 })
            },
            label = "bottom_bar_mode"
        ) { targetMode ->
            when (targetMode) {
                BottomBarMode.BUBBLE -> {
                    CollapsedToolbarBubble(
                        tab = tab,
                        tabCount = tabCount,
                        mediaCount = mediaCount,
                        onExpand = onExpandBubble
                    )
                }

                BottomBarMode.OPEN_WITH -> {
                    openWith?.let { OpenWithToolbar(it, tab.isPrivate, onDismissOpenWith) }
                }

                BottomBarMode.EDITING -> {
                    EditingBottomSearchBar(
                        tab = tab,
                        inputValue = inputValue,
                        searchEngine = searchEngine,
                        onInputChange = onInputChange,
                        onSubmit = onSubmit,
                        onCancelEditing = onCancelEditing
                    )
                }

                BottomBarMode.TOOLBAR -> {
                    ExpandedBottomToolbarWithSearch(
                        tab = tab,
                        tabCount = tabCount,
                        mediaCount = mediaCount,
                        trackingProtectionEnabled = trackingProtectionEnabled,
                        onStartEditing = onStartEditing,
                        onReloadOrStop = onReloadOrStop,
                        onOpenMediaRadar = onOpenMediaRadar,
                        onHome = onHome,
                        onOpenTabs = onOpenTabs,
                        onOpenMenu = onOpenMenu,
                        onSwipeCollapse = {
                            if (!tab.isHomePage) onCollapseToBubble()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CollapsedToolbarBubble(
    tab: BrowserTab,
    tabCount: Int,
    mediaCount: Int,
    onExpand: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val accent = if (tab.isPrivate) palette.privateAccent else palette.accentBright

    LiquidGlassPill(
        modifier = Modifier
            .height(40.dp)
            .testTag("toolbar_bubble"),
        elevated = true,
        accented = true,
        isPrivate = tab.isPrivate,
        shadowElevation = 18.dp,
        contentPadding = PaddingValues(horizontal = 16.dp),
        onClick = onExpand
    ) {
        Row(
            modifier = Modifier.fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (tab.isLoading && tab.isWebUrl) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = accent
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Expand toolbar",
                    tint = accent,
                    modifier = Modifier.size(19.dp)
                )
            }

            if (tab.displayAddress.isNotBlank()) {
                Text(
                    text = tab.displayAddress.take(18),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (mediaCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(GlassShapes.Pill))
                        .background(if (tab.isPrivate) palette.privateContainer else palette.accentContainer)
                        .border(0.8.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(GlassShapes.Pill))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = "$mediaCount media detected",
                        tint = accent,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (mediaCount > 99) "99+" else mediaCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        color = accent
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (tab.isPrivate) palette.privateContainer else palette.accentContainer)
                    .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (tabCount > 99) "∞" else tabCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = accent
                )
            }
        }
    }
}

@Composable
private fun EditingBottomSearchBar(
    tab: BrowserTab,
    inputValue: String,
    searchEngine: SearchEngine,
    onInputChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onCancelEditing: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val accent = if (tab.isPrivate) palette.privateAccent else palette.accentBright
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LiquidGlassPill(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .testTag("bottom_search_editing"),
        elevated = true,
        accented = true,
        isPrivate = tab.isPrivate,
        shadowElevation = 22.dp,
        contentPadding = PaddingValues(start = 10.dp, end = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (tab.isPrivate) palette.privateContainer else palette.accentContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            BasicTextField(
                value = inputValue,
                onValueChange = onInputChange,
                singleLine = true,
                cursorBrush = SolidColor(accent),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Go,
                    keyboardType = KeyboardType.Uri
                ),
                keyboardActions = KeyboardActions(onGo = { onSubmit(inputValue) }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .testTag("address_input"),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (inputValue.isEmpty()) {
                            Text(
                                text = if (tab.isPrivate) {
                                    stringResource(R.string.private_search_placeholder)
                                } else {
                                    stringResource(R.string.search_placeholder)
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                }
            )

            if (inputValue.isNotEmpty()) {
                LiquidGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_clear),
                    onClick = { onInputChange("") },
                    iconSize = 18.dp
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.goat_badge),
                    contentDescription = searchEngine.shortBadge,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .padding(4.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
            }

            LiquidGlassIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Go",
                onClick = {
                    if (inputValue.isNotBlank()) onSubmit(inputValue) else onCancelEditing()
                },
                active = inputValue.isNotBlank(),
                isPrivate = tab.isPrivate,
                iconSize = 18.dp
            )
        }
    }
}

@Composable
private fun ExpandedBottomToolbarWithSearch(
    tab: BrowserTab,
    tabCount: Int,
    mediaCount: Int,
    trackingProtectionEnabled: Boolean,
    onStartEditing: () -> Unit,
    onReloadOrStop: () -> Unit,
    onOpenMediaRadar: () -> Unit,
    onHome: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenMenu: () -> Unit,
    onSwipeCollapse: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val accent = if (tab.isPrivate) palette.privateAccent else palette.accentBright
    val animatedProgress by animateFloatAsState(
        targetValue = if (tab.isLoading && tab.isWebUrl) tab.progress.coerceIn(0.08f, 1f) else 0f,
        label = "search_bar_progress"
    )
    val addressText = tab.displayAddress

    LiquidGlassPill(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .pointerInput(tab.isHomePage) {
                var dragSum = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragSum = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        dragSum += dragAmount
                        if (dragSum > 28f) {
                            onSwipeCollapse()
                            dragSum = 0f
                        }
                    }
                )
            }
            .testTag("bottom_toolbar"),
        elevated = true,
        accented = tab.isPrivate,
        isPrivate = tab.isPrivate,
        shadowElevation = 18.dp,
        contentPadding = PaddingValues(start = 6.dp, end = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // Embedded Search / Address Bar with internal loading progress bar (replaces Back/Forward)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(GlassShapes.Pill))
                    .background(palette.glassFillSubtle)
                    .border(
                        width = 0.8.dp,
                        color = if (tab.isLoading && tab.isWebUrl) accent.copy(alpha = 0.55f) else palette.hairlineBorder,
                        shape = RoundedCornerShape(GlassShapes.Pill)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = accent),
                        role = Role.Button,
                        onClick = onStartEditing
                    )
                    .testTag("address_bar")
            ) {
                // Internal luminous loading progress fill swept inside the search bar pill
                if (animatedProgress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(animatedProgress)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        accent.copy(alpha = 0.14f),
                                        accent.copy(alpha = 0.34f),
                                    )
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .height(2.5.dp)
                            .fillMaxWidth(animatedProgress)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        palette.accent,
                                        accent,
                                        Color.White.copy(alpha = 0.85f)
                                    )
                                )
                            )
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .padding(start = 10.dp, end = if (tab.isWebUrl) 0.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when {
                            tab.isPrivate -> Icons.Rounded.VisibilityOff
                            tab.isHomePage || tab.isGoatSearchUrl -> Icons.Rounded.Search
                            tab.isSecure -> Icons.Rounded.Lock
                            else -> Icons.Rounded.LockOpen
                        },
                        contentDescription = when {
                            tab.isPrivate -> "Private session"
                            tab.isSecure && !tab.isGoatSearchUrl -> "Secure HTTPS connection"
                            else -> "Search bar"
                        },
                        tint = when {
                            tab.isPrivate -> palette.privateAccent
                            tab.isSecure && !tab.isHomePage && !tab.isGoatSearchUrl -> palette.success
                            else -> accent
                        },
                        modifier = Modifier.size(16.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = if (addressText.isNotBlank()) {
                            addressText
                        } else if (tab.isPrivate) {
                            "Private search…"
                        } else {
                            "Search or URL"
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (addressText.isNotBlank()) FontWeight.Medium else FontWeight.Normal
                        ),
                        color = if (addressText.isNotBlank()) palette.textPrimary else palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (trackingProtectionEnabled && tab.trackersBlocked > 0 && !tab.isHomePage && !tab.isGoatSearchUrl) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "${tab.trackersBlocked} trackers blocked",
                            tint = accent,
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .size(13.dp)
                        )
                    }

                    if (tab.isWebUrl) {
                        LiquidGlassIconButton(
                            icon = if (tab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                            contentDescription = if (tab.isLoading) {
                                stringResource(R.string.action_stop)
                            } else {
                                stringResource(R.string.action_reload)
                            },
                            onClick = onReloadOrStop,
                            isPrivate = tab.isPrivate,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("reload_button")
                        )
                    }
                }
            }

            // Media Detector button with live detected count badge (no popup notifications)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = accent),
                        role = Role.Button,
                        onClick = onOpenMediaRadar
                    )
                    .testTag("bottom_media_radar_button"),
                contentAlignment = Alignment.Center
            ) {
                if (mediaCount > 0) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (tab.isPrivate) palette.privateContainer else palette.accentContainer)
                            .border(0.9.dp, accent.copy(alpha = 0.65f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Radar,
                            contentDescription = "Media Detector ($mediaCount detected)",
                            tint = accent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 5.dp, end = 3.dp)
                            .clip(CircleShape)
                            .background(if (tab.isPrivate) palette.privateAccent else palette.accent)
                            .padding(horizontal = 4.5.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (mediaCount > 99) "99+" else mediaCount.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                lineHeight = 10.sp
                            ),
                            color = Color.White
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = "Media Detector",
                        tint = palette.iconInactive,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            // Home
            LiquidGlassIconButton(
                icon = Icons.Rounded.Home,
                contentDescription = stringResource(R.string.action_home),
                onClick = onHome,
                active = tab.isHomePage,
                showSurface = tab.isHomePage,
                isPrivate = tab.isPrivate,
                iconSize = 21.dp,
                modifier = Modifier.testTag("nav_home_button")
            )

            // Tab Counter (48dp touch target)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = accent),
                        role = Role.Button,
                        onClick = onOpenTabs
                    )
                    .testTag("tabs_button"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (tab.isPrivate) palette.privateContainer else palette.glassFillSubtle
                        )
                        .border(
                            width = 1.6.dp,
                            color = if (tab.isPrivate) palette.privateAccent else palette.iconActive,
                            shape = RoundedCornerShape(7.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (tabCount > 99) "∞" else tabCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = if (tabCount > 9) 10.sp else 11.sp
                        ),
                        color = if (tab.isPrivate) palette.privateAccent else palette.iconActive
                    )
                }
            }

            // Menu
            LiquidGlassIconButton(
                icon = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.action_menu),
                onClick = onOpenMenu,
                isPrivate = tab.isPrivate,
                iconSize = 21.dp,
                modifier = Modifier.testTag("menu_button")
            )
        }
    }
}

/**
 * Collapsible floating Liquid Glass Find-in-Page control strip (anchored at top when active).
 */
@Composable
fun FloatingFindInPageBar(
    state: FindInPageState,
    isPrivate: Boolean,
    onQueryChange: (String) -> Unit,
    onFindPrev: () -> Unit,
    onFindNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val accent = if (isPrivate) palette.privateAccent else palette.accentBright

    AnimatedVisibility(
        visible = state.active,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        LiquidGlassPill(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp)
                .height(50.dp),
            elevated = true,
            accented = true,
            isPrivate = isPrivate,
            contentPadding = PaddingValues(start = 14.dp, end = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                BasicTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    cursorBrush = SolidColor(accent),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.textPrimary),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (state.query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.action_find_in_page),
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textTertiary
                            )
                        }
                        inner()
                    }
                )
                LiquidGlassIconButton(
                    icon = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Previous match",
                    onClick = onFindPrev,
                    iconSize = 20.dp
                )
                LiquidGlassIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Next match",
                    onClick = onFindNext,
                    iconSize = 20.dp
                )
                LiquidGlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onClose,
                    iconSize = 18.dp
                )
            }
        }
    }
}

/** The toolbar while a link can leave the browser: just the apps' icons and a close button. */
@Composable
private fun OpenWithToolbar(request: AppOpenRequest, isPrivate: Boolean, onDismiss: () -> Unit) {
    val palette = LocalGlassPalette.current
    LiquidGlassPill(
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("open_with_toolbar"),
        elevated = true,
        accented = isPrivate,
        isPrivate = isPrivate,
        shadowElevation = 18.dp,
        contentPadding = PaddingValues(start = 12.dp, end = 2.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                request.apps.forEach { app ->
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(onClickLabel = "Open with ${app.name}") { onDismiss(); app.open() },
                        contentAlignment = Alignment.Center
                    ) {
                        val icon = remember(app) { app.icon?.toBitmap(96, 96)?.asImageBitmap() }
                        if (icon != null) {
                            Image(icon, contentDescription = app.name, modifier = Modifier.size(36.dp))
                        } else {
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = app.name,
                                tint = palette.iconActive
                            )
                        }
                    }
                }
            }
            LiquidGlassIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Stay in the browser",
                onClick = onDismiss,
                isPrivate = isPrivate,
                iconSize = 20.dp
            )
        }
    }
}
