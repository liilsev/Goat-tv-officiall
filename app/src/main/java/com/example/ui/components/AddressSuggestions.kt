package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.GoatBrowserApp
import com.example.ui.designsystem.LiquidGlassCard
import com.example.ui.designsystem.LocalGlassPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URL

private data class Suggestion(val text: String, val url: String, val icon: ImageVector)

/** Words other people search for, from DuckDuckGo's suggestion service. */
private fun webSuggestions(query: String): List<String> = runCatching {
    val connection = URL("https://duckduckgo.com/ac/?type=list&q=${Uri.encode(query)}").openConnection().apply {
        connectTimeout = 3_000
        readTimeout = 3_000
    }
    val words = JSONArray(connection.getInputStream().use { it.readBytes().decodeToString() }).getJSONArray(1)
    (0 until words.length()).map { words.getString(it) }
}.getOrDefault(emptyList())

/** Matches from bookmarks, history and the web while an address is typed. */
@Composable
fun AddressSuggestions(query: String, isPrivate: Boolean, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as? GoatBrowserApp ?: return
    var suggestions by remember { mutableStateOf(emptyList<Suggestion>()) }
    val typed = query.trim()

    LaunchedEffect(typed, isPrivate) {
        if (typed.isEmpty()) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(200)
        val local = withContext(Dispatchers.IO) {
            fun matches(title: String, url: String) = title.contains(typed, true) || url.contains(typed, true)
            val saved = app.database.bookmarkDao().getAll().filter { matches(it.title, it.url) }
                .take(2).map { Suggestion(it.title, it.url, Icons.Rounded.Bookmarks) }
            val visited = app.database.historyDao().getAll().asSequence().filter { matches(it.title, it.url) }
                .distinctBy { it.url }.take(3).map { Suggestion(it.title, it.url, Icons.Rounded.History) }.toList()
            (saved + visited).distinctBy { it.url }
        }
        suggestions = local
        // Never send typing from private tabs, or anything that looks like an address.
        val looksLikeAddress = "://" in typed || (' ' !in typed && '.' in typed)
        if (isPrivate || looksLikeAddress || !app.preferences.stateFlow.first().searchSuggestions) return@LaunchedEffect
        val web = withContext(Dispatchers.IO) { webSuggestions(typed) }
        suggestions = local + web.take(5).map { Suggestion(it, it, Icons.Rounded.Search) }
    }

    if (suggestions.isEmpty()) return
    val palette = LocalGlassPalette.current
    LiquidGlassCard(
        modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp),
        isPrivate = isPrivate,
        contentPadding = PaddingValues(6.dp),
    ) {
        Column {
            suggestions.take(6).forEach { suggestion ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onPick(suggestion.url) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(suggestion.icon, null, tint = palette.accentBright, modifier = Modifier.size(18.dp))
                    Text(
                        suggestion.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
