package com.example.browser

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/** A pending "open this in another app?" question. */
data class AppOpenRequest(val appName: String, val open: () -> Unit)

/** Hands links and shares over to other installed apps. */
object ExternalApps {

    private val internalSchemes = setOf(
        "http", "https", "about", "file", "content", "javascript", "data", "blob", "resource", "moz-extension"
    )
    private val askedHosts = mutableSetOf<String>()

    fun share(context: Context, title: String?, text: String?, url: String?): Boolean {
        val body = listOfNotNull(text, url).filter { it.isNotBlank() }.distinct().joinToString("\n")
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, title.orEmpty())
            .putExtra(Intent.EXTRA_TEXT, body.ifBlank { title.orEmpty() })
        return start(context, Intent.createChooser(send, title?.ifBlank { null } ?: "Share"))
    }

    fun isExternalScheme(url: String): Boolean {
        val scheme = Uri.parse(url).scheme?.lowercase() ?: return false
        return scheme !in internalSchemes
    }

    /** intent://, vnd.youtube:, tel:, mailto: and similar links. */
    fun schemeRequest(context: Context, url: String, loadFallback: (String) -> Unit): AppOpenRequest? {
        val intent = runCatching {
            if (url.startsWith("intent:")) {
                Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
            }
        }.getOrNull() ?: return null
        // A web page must only reach activities that accept links from browsers.
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        intent.component = null
        intent.selector = null
        val fallback = intent.getStringExtra("browser_fallback_url")
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        return AppOpenRequest("another app") {
            if (!start(context, intent)) fallback?.let(loadFallback)
        }
    }

    /** A web link that an installed app (not a browser) claims, e.g. youtube.com. Asked once per site. */
    fun webLinkRequest(context: Context, url: String): AppOpenRequest? {
        val uri = Uri.parse(url)
        val host = uri.host?.lowercase() ?: return null
        if (host in askedHosts) return null
        val packages = context.packageManager
        fun handlers(target: Uri, flags: Int) = packages.queryIntentActivities(
            Intent(Intent.ACTION_VIEW, target).addCategory(Intent.CATEGORY_BROWSABLE), flags
        )
        val browsers = handlers(Uri.parse("https://example.invalid/"), PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }
            .toSet()
        val match = handlers(uri, PackageManager.GET_RESOLVED_FILTER).firstOrNull {
            val name = it.activityInfo.packageName
            name != context.packageName && name !in browsers && (it.filter?.countDataAuthorities() ?: 0) > 0
        } ?: return null
        askedHosts.add(host)
        val intent = Intent(Intent.ACTION_VIEW, uri).setPackage(match.activityInfo.packageName)
        return AppOpenRequest(match.loadLabel(packages).toString()) { start(context, intent) }
    }

    private fun start(context: Context, intent: Intent): Boolean =
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
}
