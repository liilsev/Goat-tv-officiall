package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.browser.SearchEngine
import com.example.ui.designsystem.LiquidGlassPill
import com.example.ui.designsystem.LocalGlassPalette

/**
 * Minimal Liquid Glass Home Screen displaying only the Goat Browser logo,
 * the Goat Search bar, and Google AdMob slots (muted video ads enabled).
 * All shortcuts, widgets, and external news feeds have been removed.
 */
@Composable
fun BrowserHomeScreen(
    isPrivate: Boolean,
    searchEngine: SearchEngine,
    onSearchTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val accent = if (isPrivate) palette.privateAccent else palette.accentBright

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 600.dp)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 36.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Logo & Wordmark
        item(key = "header_logo") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .testTag("home_logo_section")
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.White)
                        .border(
                            width = 1.5.dp,
                            color = accent.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(22.dp)
                        )
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.goat_emblem_icon),
                        contentDescription = stringResource(R.string.label_logo_cd),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(4.dp)
                    )
                }
                Text(
                    text = if (isPrivate) "GOAT PRIVATE" else "GOAT BROWSER",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.8.sp
                    ),
                    color = palette.textPrimary
                )
            }
        }

        // Large Liquid Glass Search Bar (Goat Search only)
        item(key = "search_bar") {
            LiquidGlassPill(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .testTag("home_search_bar"),
                elevated = true,
                accented = true,
                isPrivate = isPrivate,
                shadowElevation = 20.dp,
                contentPadding = PaddingValues(start = 10.dp, end = 18.dp),
                onClick = onSearchTap
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (isPrivate) palette.privateContainer else palette.accentContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.goat_search_logo),
                            contentDescription = "Goat Search",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (isPrivate) {
                            stringResource(R.string.private_search_placeholder)
                        } else {
                            stringResource(R.string.search_placeholder)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search with Goat Search",
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // AdMob-only feed slots (silenced video ads enabled globally)
        item(key = "ad_slot_hero") {
            HomeAdMobCard(
                slot = HomeAdSlot.HERO_VIDEO_RECT,
                isPrivate = isPrivate
            )
        }

        item(key = "ad_slot_mid_banner") {
            HomeAdMobCard(
                slot = HomeAdSlot.INFEED_LARGE_BANNER,
                isPrivate = isPrivate
            )
        }

        item(key = "ad_slot_infeed_rect") {
            HomeAdMobCard(
                slot = HomeAdSlot.INFEED_VIDEO_RECT,
                isPrivate = isPrivate
            )
        }

        item(key = "ad_slot_footer") {
            HomeAdMobCard(
                slot = HomeAdSlot.FOOTER_BANNER,
                isPrivate = isPrivate
            )
        }
    }
}
