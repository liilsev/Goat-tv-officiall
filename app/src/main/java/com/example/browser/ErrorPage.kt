package com.example.browser

import android.net.Uri
import android.text.TextUtils
import org.mozilla.geckoview.WebRequestError

/** The page shown when a site cannot be opened. */
internal object ErrorPage {
    /** Starts every error page address, so it never shows in the address bar. */
    const val PREFIX = "data:text/html;charset=utf-8,%3C!--goat-error--%3E"

    fun build(uri: String?, error: WebRequestError): String {
        val (title, hint) = when (error.code) {
            WebRequestError.ERROR_OFFLINE -> "No internet" to "Check your Wi-Fi or mobile data."
            WebRequestError.ERROR_UNKNOWN_HOST -> "Site not found" to "Check the address for typing mistakes."
            WebRequestError.ERROR_NET_TIMEOUT -> "The site took too long" to "Try again in a moment."
            WebRequestError.ERROR_CONNECTION_REFUSED -> "Connection refused" to "The site may be down."
            WebRequestError.ERROR_HTTPS_ONLY -> "No secure connection" to "This site does not offer HTTPS."
            else -> when (error.category) {
                WebRequestError.ERROR_CATEGORY_SECURITY ->
                    "Connection not secure" to "The site's certificate could not be verified."
                WebRequestError.ERROR_CATEGORY_SAFEBROWSING ->
                    "Dangerous site blocked" to "This site is reported as harmful."
                else -> "Site can't be reached" to "Check your connection and try again."
            }
        }
        val address = uri.orEmpty()
        val retry = if (address.startsWith("http://") || address.startsWith("https://")) {
            """<a href="${TextUtils.htmlEncode(address)}">Try again</a>"""
        } else {
            ""
        }
        val html = """<meta name="viewport" content="width=device-width,initial-scale=1">
            <meta name="color-scheme" content="light dark">
            <title>${TextUtils.htmlEncode(title)}</title>
            <style>
              body{font-family:sans-serif;text-align:center;padding:25vh 24px 0;margin:0}
              h1{font-size:22px} p{opacity:.7;word-break:break-all}
              a{display:inline-block;margin-top:20px;padding:12px 32px;border-radius:24px;
                background:#2f6fed;color:#fff;text-decoration:none}
            </style>
            <h1>${TextUtils.htmlEncode(title)}</h1><p>${TextUtils.htmlEncode(hint)}</p>
            <p><small>${TextUtils.htmlEncode(address)}</small></p>$retry"""
        return PREFIX + Uri.encode(html)
    }
}
