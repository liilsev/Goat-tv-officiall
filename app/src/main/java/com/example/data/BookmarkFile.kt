package com.example.data

import android.text.Html
import android.text.TextUtils

/** The bookmarks HTML format that Chrome and Firefox export and import. */
object BookmarkFile {

    fun write(bookmarks: List<BookmarkEntity>): String = buildString {
        append("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n")
        append("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n")
        append("<TITLE>Bookmarks</TITLE>\n<H1>Bookmarks</H1>\n<DL><p>\n")
        bookmarks.groupBy { it.folder }.forEach { (folder, items) ->
            append("<DT><H3>${TextUtils.htmlEncode(folder)}</H3>\n<DL><p>\n")
            items.forEach {
                append("<DT><A HREF=\"${TextUtils.htmlEncode(it.url)}\" ADD_DATE=\"${it.createdAt / 1000}\">")
                append("${TextUtils.htmlEncode(it.title)}</A>\n")
            }
            append("</DL><p>\n")
        }
        append("</DL><p>\n")
    }

    fun read(html: String): List<BookmarkEntity> {
        val entry = Regex("<H3[^>]*>(.*?)</H3>|<A\\s[^>]*HREF=\"([^\"]*)\"[^>]*>(.*?)</A>", RegexOption.IGNORE_CASE)
        var folder = "Favorites"
        return entry.findAll(html).mapNotNull { match ->
            val (heading, href, title) = match.destructured
            if (heading.isNotEmpty()) {
                folder = plain(heading)
                return@mapNotNull null
            }
            val url = plain(href)
            if (!url.startsWith("http://") && !url.startsWith("https://")) return@mapNotNull null
            BookmarkEntity(title = plain(title).ifBlank { url }, url = url, folder = folder)
        }.toList()
    }

    private fun plain(text: String): String = Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY).toString().trim()
}
