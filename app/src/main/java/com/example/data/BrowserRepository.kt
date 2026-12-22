package com.example.data

import com.example.browser.BrowserTab
import kotlinx.coroutines.flow.Flow

class BrowserRepository(private val database: BrowserDatabase) {

    val bookmarks: Flow<List<BookmarkEntity>> = database.bookmarkDao().observeAll()
    val history: Flow<List<HistoryEntity>> = database.historyDao().observeRecent()
    val shortcuts: Flow<List<ShortcutEntity>> = database.shortcutDao().observeAll()
    val closedTabs: Flow<List<ClosedTabEntity>> = database.closedTabDao().observeRecent()
    val downloads: Flow<List<DownloadEntity>> = database.downloadDao().observeAll()

    suspend fun seedDefaultShortcutsIfEmpty() {
        if (database.shortcutDao().count() == 0) {
            database.shortcutDao().insertAll(
                listOf(
                    ShortcutEntity(title = "Goat Search", url = BrowserTab.HOME_URL, monogram = "GS", accentHex = 0xFF9B5CFF, sortOrder = 0),
                    ShortcutEntity(title = "Wikipedia", url = "https://www.wikipedia.org", monogram = "W", accentHex = 0xFF9B5CFF, sortOrder = 1),
                    ShortcutEntity(title = "GitHub", url = "https://github.com", monogram = "G", accentHex = 0xFF6366F1, sortOrder = 2),
                    ShortcutEntity(title = "YouTube", url = "https://m.youtube.com", monogram = "Y", accentHex = 0xFFEF4444, sortOrder = 3),
                    ShortcutEntity(title = "MDN Docs", url = "https://developer.mozilla.org", monogram = "M", accentHex = 0xFF38BDF8, sortOrder = 4),
                    ShortcutEntity(title = "Archive", url = "https://archive.org", monogram = "A", accentHex = 0xFFD946EF, sortOrder = 5),
                )
            )
        }
    }

    suspend fun toggleBookmark(title: String, url: String, folder: String = "Favorites"): Boolean {
        val existing = database.bookmarkDao().findByUrl(url)
        return if (existing != null) {
            database.bookmarkDao().deleteByUrl(url)
            false
        } else {
            database.bookmarkDao().insert(BookmarkEntity(title = title.ifBlank { url }, url = url, folder = folder))
            true
        }
    }

    suspend fun addBookmark(title: String, url: String, folder: String = "Favorites") {
        database.bookmarkDao().insert(BookmarkEntity(title = title, url = url, folder = folder))
    }

    suspend fun updateBookmark(bookmark: BookmarkEntity) {
        database.bookmarkDao().update(bookmark)
    }

    suspend fun deleteBookmark(id: Long) {
        database.bookmarkDao().deleteById(id)
    }

    suspend fun recordHistory(title: String, url: String) {
        if (url.isBlank() || url == BrowserTab.HOME_URL || url.startsWith("about:")) return
        database.historyDao().insert(
            HistoryEntity(title = title.ifBlank { url }, url = url, visitedAt = System.currentTimeMillis())
        )
    }

    suspend fun deleteHistory(id: Long) = database.historyDao().deleteById(id)
    suspend fun clearHistory() = database.historyDao().clearAll()

    suspend fun saveShortcut(shortcut: ShortcutEntity) = database.shortcutDao().insert(shortcut)
    suspend fun updateShortcut(shortcut: ShortcutEntity) = database.shortcutDao().update(shortcut)
    suspend fun deleteShortcut(id: Long) = database.shortcutDao().deleteById(id)

    suspend fun recordClosedTab(title: String, url: String) {
        if (url.isBlank() || url == BrowserTab.HOME_URL) return
        database.closedTabDao().insert(ClosedTabEntity(title = title.ifBlank { url }, url = url))
    }

    suspend fun clearClosedTabs() = database.closedTabDao().clearAll()

    suspend fun insertDownload(item: DownloadEntity): Long = database.downloadDao().insert(item)
    suspend fun getDownloadById(id: Long): DownloadEntity? = database.downloadDao().getById(id)
    suspend fun updateDownload(item: DownloadEntity) = database.downloadDao().update(item)
    suspend fun updateDownloadStatus(id: Long, status: String) = database.downloadDao().updateStatus(id, status)
    suspend fun deleteDownload(id: Long) = database.downloadDao().deleteById(id)

    suspend fun loadSavedNormalTabs(): List<BrowserTab> {
        return database.savedTabDao().getAll().map {
            val bareGoatSearch = it.url.equals(com.example.browser.SearchEngine.GOAT_SEARCH.homeUrl, ignoreCase = true) ||
                it.url.equals("${com.example.browser.SearchEngine.GOAT_SEARCH.homeUrl}/", ignoreCase = true)
            val migratedUrl = when {
                it.url.isBlank() || it.url == "about:blank" || bareGoatSearch -> BrowserTab.HOME_URL
                else -> com.example.browser.SearchEngineBlocker.redirectIfBlocked(it.url) ?: it.url
            }
            BrowserTab(
                id = it.id,
                url = migratedUrl,
                title = if (migratedUrl == BrowserTab.HOME_URL) "New Tab" else it.title,
                isPrivate = false,
                isSecure = migratedUrl.startsWith("https://", ignoreCase = true),
                desktopMode = it.desktopMode,
                groupName = it.groupName,
                lastAccessedAt = it.lastAccessedAt
            )
        }
    }

    suspend fun persistNormalTabs(tabs: List<BrowserTab>) {
        val normalTabs = tabs.filter { !it.isPrivate }
        database.savedTabDao().clearAll()
        if (normalTabs.isNotEmpty()) {
            database.savedTabDao().upsertAll(
                normalTabs.map {
                    SavedTabEntity(
                        id = it.id,
                        url = it.url,
                        title = it.title,
                        desktopMode = it.desktopMode,
                        groupName = it.groupName,
                        lastAccessedAt = it.lastAccessedAt
                    )
                }
            )
        }
    }
}
