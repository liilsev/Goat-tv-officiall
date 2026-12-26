package com.example.browser

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri

/** One app that can take a link. */
data class AppChoice(val name: String, val icon: Drawable?, val open: () -> Unit)

/** A link another app can open: the toolbar shows these apps' icons. */
data class AppOpenRequest(val apps: List<AppChoice>)

/** Hands links and shares over to other installed apps. */
object ExternalApps {

    private val internalSchemes = setOf(
        "http", "https", "about", "file", "content", "javascript", "data", "blob", "resource", "moz-extension"
    )
    private const val MAX_APPS = 8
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
        fun openWith(target: Intent) {
            if (!start(context, target)) fallback?.let(loadFallback)
        }
        val packages = context.packageManager
        val apps = packages.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .take(MAX_APPS)
            .map { match ->
                val target = Intent(intent).setPackage(match.activityInfo.packageName)
                AppChoice(match.loadLabel(packages).toString(), match.loadIcon(packages)) { openWith(target) }
            }
        // Android may hide the app from us although it can still be started.
        return AppOpenRequest(apps.ifEmpty { listOf(AppChoice("Open in app", null) { openWith(intent) }) })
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
        val apps = handlers(uri, PackageManager.GET_RESOLVED_FILTER)
            .filter {
                val name = it.activityInfo.packageName
                name != context.packageName && name !in browsers && (it.filter?.countDataAuthorities() ?: 0) > 0
            }
            .distinctBy { it.activityInfo.packageName }
            .take(MAX_APPS)
            .map { match ->
                val intent = Intent(Intent.ACTION_VIEW, uri).setPackage(match.activityInfo.packageName)
                AppChoice(match.loadLabel(packages).toString(), match.loadIcon(packages)) { start(context, intent) }
            }
        if (apps.isEmpty()) return null
        askedHosts.add(host)
        return AppOpenRequest(apps)
    }

    private fun start(context: Context, intent: Intent): Boolean =
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
}
