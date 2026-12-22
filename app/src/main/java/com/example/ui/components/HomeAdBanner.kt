package com.example.ui.components

import android.util.Log
import android.view.Gravity
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.GoatBrowserApp
import com.example.R
import com.example.ui.designsystem.GlassShapes
import com.example.ui.designsystem.LiquidGlassBadge
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LocalGlassPalette
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import kotlinx.coroutines.delay

enum class HomeAdSlot(
    val tag: String,
    val label: String,
    val adSize: AdSize,
    val minHeightDp: Dp,
    val showsMutedVideoTag: Boolean,
) {
    HERO_VIDEO_RECT(
        tag = "home_admob_hero",
        label = "Sponsored • Muted Video",
        adSize = AdSize.MEDIUM_RECTANGLE,
        minHeightDp = 250.dp,
        showsMutedVideoTag = true,
    ),
    INFEED_LARGE_BANNER(
        tag = "home_admob_mid_banner",
        label = "Sponsored",
        adSize = AdSize.LARGE_BANNER,
        minHeightDp = 100.dp,
        showsMutedVideoTag = false,
    ),
    INFEED_VIDEO_RECT(
        tag = "home_admob_infeed_rect",
        label = "Sponsored • Muted Video",
        adSize = AdSize.MEDIUM_RECTANGLE,
        minHeightDp = 250.dp,
        showsMutedVideoTag = true,
    ),
    FOOTER_BANNER(
        tag = "home_admob_footer",
        label = "Sponsored",
        adSize = AdSize.BANNER,
        minHeightDp = 50.dp,
        showsMutedVideoTag = false,
    ),
}

private enum class AdLoadState {
    LOADING,
    LOADED,
    FAILED
}

/**
 * Reusable Liquid Glass AdMob slot supporting silenced video ads (`MobileAds.setAppMuted(true)`).
 * Bound to the configured Home Screen ad unit ID (`ca-app-pub-3574808366120506/1754493694`)
 * with clear AD attribution and lifecycle cleanup.
 */
@Composable
fun HomeAdMobCard(
    slot: HomeAdSlot,
    isPrivate: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val adUnitId = stringResource(id = R.string.admob_home_ad_unit_id)

    val adsReady by GoatBrowserApp.adsInitialized.collectAsStateWithLifecycle()
    val adsInitFailed by GoatBrowserApp.adsInitFailed.collectAsStateWithLifecycle()

    var adState by remember(slot) { mutableStateOf(AdLoadState.LOADING) }
    var failureDetail by remember(slot) { mutableStateOf("") }
    var adView by remember(adUnitId, slot) { mutableStateOf<AdView?>(null) }

    LaunchedEffect(adsReady, adsInitFailed, adUnitId, slot) {
        if (adsInitFailed) {
            adState = AdLoadState.FAILED
            failureDetail = "Ads unavailable"
            return@LaunchedEffect
        }
        if (!adsReady || adView != null) return@LaunchedEffect
        // Stagger AdView creation so the home screen stays responsive and WebView init never stalls startup.
        delay(200L + slot.ordinal * 220L)
        runCatching {
            val view = AdView(context).apply {
                setAdSize(slot.adSize)
                this.adUnitId = adUnitId
                adListener = object : AdListener() {
                    override fun onAdLoaded() {
                        adState = AdLoadState.LOADED
                        failureDetail = ""
                        Log.i("HomeAdMobCard", "${slot.tag} loaded (muted video enabled)")
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        adState = AdLoadState.FAILED
                        failureDetail = error.message
                        Log.w("HomeAdMobCard", "${slot.tag} failed (${error.code}): ${error.message}")
                    }
                }
                loadAd(AdRequest.Builder().build())
            }
            adView = view
        }.onFailure { err ->
            adState = AdLoadState.FAILED
            failureDetail = err.message ?: "Ads unavailable"
            Log.w("HomeAdMobCard", "${slot.tag} creation failed: ${err.message}")
        }
    }

    DisposableEffect(lifecycleOwner, adView) {
        val currentAdView = adView
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> runCatching { currentAdView?.resume() }
                Lifecycle.Event.ON_PAUSE -> runCatching { currentAdView?.pause() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { currentAdView?.destroy() }
        }
    }

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag(slot.tag),
        cornerRadius = GlassShapes.CardLarge,
        isPrivate = isPrivate,
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LiquidGlassBadge(
                        text = stringResource(R.string.label_ad_badge),
                        accented = true,
                        isPrivate = isPrivate
                    )
                    if (slot.showsMutedVideoTag) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = "Silenced video ads enabled",
                            tint = palette.textTertiary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = slot.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = palette.textTertiary
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = slot.minHeightDp)
                    .clip(RoundedCornerShape(GlassShapes.CardSmall))
                    .background(palette.glassFillSubtle),
                contentAlignment = Alignment.Center
            ) {
                val currentAdView = adView
                if (currentAdView != null) {
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                layoutParams = FrameLayout.LayoutParams(
                                    FrameLayout.LayoutParams.MATCH_PARENT,
                                    FrameLayout.LayoutParams.WRAP_CONTENT
                                )
                                (currentAdView.parent as? FrameLayout)?.removeView(currentAdView)
                                addView(
                                    currentAdView,
                                    FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.WRAP_CONTENT,
                                        FrameLayout.LayoutParams.WRAP_CONTENT,
                                        Gravity.CENTER
                                    )
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                when (adState) {
                    AdLoadState.LOADING -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = if (isPrivate) palette.privateAccent else palette.accentBright
                            )
                            Text(
                                text = stringResource(R.string.label_ad_loading),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary
                            )
                        }
                    }

                    AdLoadState.FAILED -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.label_ad_unavailable),
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            if (failureDetail.isNotBlank() && slot.minHeightDp >= 100.dp) {
                                Text(
                                    text = failureDetail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textTertiary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    AdLoadState.LOADED -> Unit
                }
            }
        }
    }
}
