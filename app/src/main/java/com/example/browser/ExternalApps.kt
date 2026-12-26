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
        val data = intent.data
        // Ask who can open the link, not only the one app the page named.
        val named = intent.`package`
        intent.`package` = null
        val scheme = data?.scheme?.lowercase()
        val apps = if (data != null && (scheme == "http" || scheme == "https")) {
            webApps(context, data)
        } else {
            choices(context, listOfNotNull(intent, data?.let { youtubeWebIntent(it) })) {
                fallback?.let(loadFallback)
            }
        }
        // Nobody else can take it: stay in the browser. Starting it anyway could
        // send the link back to ourselves and make Android ask about that.
        if (apps.isEmpty()) {
            fallback?.let(loadFallback)
            return null
        }
        return AppOpenRequest(apps.sortedByDescending { it.first == named }.map { it.second }.take(MAX_APPS))
    }

    /** A web link that installed apps (not browsers) claim, e.g. youtube.com. Asked once per site. */
    fun webLinkRequest(context: Context, url: String): AppOpenRequest? {
        val uri = Uri.parse(url)
        val host = uri.host?.lowercase() ?: return null
        if (host in askedHosts) return null
        val apps = webApps(context, uri).map { it.second }.take(MAX_APPS)
        if (apps.isEmpty()) return null
        askedHosts.add(host)
        return AppOpenRequest(apps)
    }

    private fun view(uri: Uri) = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)

    /** Official and unofficial apps alike that say they handle this web address. */
    private fun webApps(context: Context, uri: Uri): List<Pair<String, AppChoice>> {
        val browsers = context.packageManager
            .queryIntentActivities(view(Uri.parse("https://example.invalid/")), PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }
            .toSet()
        val targets = mutableListOf(view(uri))
        val id = youtubeId(uri)
        if (id != null) {
            // Alternative YouTube apps may claim only one of these forms.
            targets += view(Uri.parse("https://www.youtube.com/watch?v=$id"))
            targets += view(Uri.parse("https://youtu.be/$id"))
            targets += view(Uri.parse("vnd.youtube:$id"))
        } else if (isYoutube(uri.host)) {
            targets += view(Uri.parse("https://www.youtube.com/"))
        }
        return choices(context, targets, skip = browsers, needsHost = true) {}
    }

    private fun choices(
        context: Context,
        targets: List<Intent>,
        skip: Set<String> = emptySet(),
        needsHost: Boolean = false,
        onFailed: () -> Unit
    ): List<Pair<String, AppChoice>> {
        val packages = context.packageManager
        val ownLabel = context.applicationInfo.loadLabel(packages).toString()
        val flags = PackageManager.MATCH_ALL or PackageManager.GET_RESOLVED_FILTER
        val found = LinkedHashMap<String, AppChoice>()
        for (intent in targets) {
            val web = intent.data?.scheme?.startsWith("http") == true
            for (match in packages.queryIntentActivities(intent, flags)) {
                val name = match.activityInfo.packageName
                if (name in found || name == context.packageName || name in skip) continue
                if (needsHost && web && (match.filter?.countDataAuthorities() ?: 0) == 0) continue
                // An older install of this browser is still "ourselves" to the user.
                if (match.activityInfo.applicationInfo.loadLabel(packages).toString() == ownLabel) continue
                val target = Intent(intent).setPackage(name)
                found[name] = AppChoice(match.loadLabel(packages).toString(), match.loadIcon(packages)) {
                    if (!start(context, target)) onFailed()
                }
            }
        }
        return found.map { it.key to it.value }
    }

    private fun isYoutube(host: String?): Boolean {
        val name = host?.lowercase() ?: return false
        return name == "youtu.be" || name == "youtube.com" || name.endsWith(".youtube.com")
    }

    private fun youtubeId(uri: Uri): String? {
        if (!uri.isHierarchical || !isYoutube(uri.host)) return null
        val id = when {
            uri.host.equals("youtu.be", ignoreCase = true) -> uri.pathSegments.firstOrNull()
            uri.pathSegments.firstOrNull() == "shorts" -> uri.pathSegments.getOrNull(1)
            else -> uri.getQueryParameter("v")
        }
        return id?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{6,20}")) }
    }

    /** vnd.youtube:ID links, offered to apps that only handle youtube.com too. */
    private fun youtubeWebIntent(uri: Uri): Intent? {
        if (uri.scheme != "vnd.youtube") return null
        val id = uri.schemeSpecificPart.trim('/').substringBefore('?')
        return view(Uri.parse("https://www.youtube.com/watch?v=$id"))
    }

    private fun start(context: Context, intent: Intent): Boolean =
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
}
