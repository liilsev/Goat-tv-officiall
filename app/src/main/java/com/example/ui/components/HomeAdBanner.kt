package com.example.ui.components

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.GoatBrowserApp
import com.example.R
import com.example.ui.designsystem.GlassShapes
import com.example.ui.designsystem.LiquidGlassBadge
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LocalGlassPalette
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView

private const val NEWS_AD_COUNT = 3

/** Kept while the app runs, so scrolling or coming back home does not request new ads. */
private object NewsAds {
    val ads = mutableStateListOf<NativeAd>()
    var error by mutableStateOf<String?>(null)
    private var requestedAt = 0L

    fun load(context: Context, adUnitId: String) {
        val now = SystemClock.elapsedRealtime()
        // AdMob ads expire after an hour; a failed request may be retried after a minute.
        val wait = if (ads.isEmpty()) 60_000L else 55 * 60_000L
        if (requestedAt != 0L && now - requestedAt < wait) return
        requestedAt = now
        error = null

        requestOne(context.applicationContext, adUnitId, received = 0, retried = false)
    }

    /**
     * One request at a time, each with its own loader: the batch call (loadAds) is the suspect
     * for "Invalid template ID", and a loader that is still busy ignores another request.
     */
    private fun requestOne(context: Context, adUnitId: String, received: Int, retried: Boolean) {
        val main = Handler(Looper.getMainLooper())
        AdLoader.Builder(context, adUnitId)
            .forNativeAd { ad ->
                if (received == 0) {
                    ads.forEach { it.destroy() }
                    ads.clear()
                }
                ads.add(ad)
                error = null
                if (received + 1 < NEWS_AD_COUNT) {
                    main.postDelayed({ requestOne(context, adUnitId, received + 1, retried = false) }, 1_000L)
                }
            }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(loadError: LoadAdError) {
                    Log.w("HomeNewsAds", "Native ad failed (${loadError.code}): ${loadError.message}")
                    if (!retried) {
                        main.postDelayed({ requestOne(context, adUnitId, received, retried = true) }, 5_000L)
                    } else {
                        error = "Ad error ${loadError.code}: ${loadError.message}"
                    }
                }
            })
            .build()
            .loadAd(AdRequest.Builder().build())
    }
}

/** Sponsored cards on the home screen, styled like a news feed and always marked as ads. */
@Composable
fun HomeNewsAds(isPrivate: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val palette = LocalGlassPalette.current
    val adUnitId = stringResource(R.string.admob_home_ad_unit_id)
    val ready by GoatBrowserApp.adsInitialized.collectAsStateWithLifecycle()

    LaunchedEffect(ready, adUnitId) {
        if (ready) runCatching { NewsAds.load(context, adUnitId) }
    }

    Column(modifier.fillMaxWidth().testTag("home_news_ads")) {
        val problem = NewsAds.error
        NewsAds.ads.forEach { ad ->
            key(ad) { NewsAdCard(ad, isPrivate, Modifier.padding(bottom = 14.dp)) }
        }
        // Below the cards, so a failed second or third ad can be seen too.
        if (problem != null) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = GlassShapes.CardLarge,
                isPrivate = isPrivate,
                contentPadding = PaddingValues(12.dp)
            ) {
                Text(problem, style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
            }
        }
    }
}

@Composable
private fun NewsAdCard(ad: NativeAd, isPrivate: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    val textColor = palette.textPrimary.toArgb()
    val mutedColor = palette.textSecondary.toArgb()
    val accent = (if (isPrivate) palette.privateAccent else palette.accentBright).toArgb()
    val container = (if (isPrivate) palette.privateContainer else palette.accentContainer).toArgb()

    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = GlassShapes.CardLarge,
        isPrivate = isPrivate,
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(Modifier.fillMaxWidth()) {
            LiquidGlassBadge(text = stringResource(R.string.label_ad_badge), accented = true, isPrivate = isPrivate)
            AndroidView(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                factory = { LayoutInflater.from(it).inflate(R.layout.view_native_news_ad, null) as NativeAdView },
                update = { view ->
                    val media = view.findViewById<MediaView>(R.id.ad_media)
                    val headline = view.findViewById<TextView>(R.id.ad_headline)
                    val body = view.findViewById<TextView>(R.id.ad_body)
                    val icon = view.findViewById<ImageView>(R.id.ad_icon)
                    val advertiser = view.findViewById<TextView>(R.id.ad_advertiser)
                    val action = view.findViewById<Button>(R.id.ad_action)

                    headline.text = ad.headline
                    headline.setTextColor(textColor)
                    body.text = ad.body
                    body.setTextColor(mutedColor)
                    body.visibility = if (ad.body.isNullOrBlank()) View.GONE else View.VISIBLE
                    icon.setImageDrawable(ad.icon?.drawable)
                    icon.visibility = if (ad.icon?.drawable == null) View.GONE else View.VISIBLE
                    advertiser.text = ad.advertiser ?: ad.store.orEmpty()
                    advertiser.setTextColor(mutedColor)
                    action.text = ad.callToAction
                    action.setTextColor(accent)
                    action.background = GradientDrawable().apply {
                        cornerRadius = 100f * view.resources.displayMetrics.density
                        setColor(container)
                    }
                    action.visibility = if (ad.callToAction.isNullOrBlank()) View.INVISIBLE else View.VISIBLE

                    view.mediaView = media
                    view.headlineView = headline
                    view.bodyView = body
                    view.iconView = icon
                    view.advertiserView = advertiser
                    view.callToActionView = action
                    media.mediaContent = ad.mediaContent
                    view.setNativeAd(ad)
                }
            )
        }
    }
}
