package st.monochrome.app.ui.search

import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.material.icons.rounded.Search
import st.monochrome.app.ui.components.MessageState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import st.monochrome.app.R
import st.monochrome.app.ui.GenreRoute
import st.monochrome.app.ui.LocalMono
import st.monochrome.app.ui.UnreleasedRoute
import st.monochrome.app.ui.components.FilterChip
import st.monochrome.app.ui.focusSurface
import st.monochrome.app.ui.theme.Mono
import st.monochrome.app.ui.theme.headingCase

private const val KEYS = "abcdefghijklmnopqrstuvwxyz0123456789"
private const val KEY_COLUMNS = 6

// Keyboard beside the results, so typing never covers them. The field above it opens the system
// keyboard for voice and other scripts.
@Composable
internal fun TvSearch(field: @Composable () -> Unit, query: String, onQuery: (String) -> Unit, keys: FocusRequester, results: @Composable () -> Unit) {
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(284.dp).fillMaxHeight().padding(start = 20.dp, end = 12.dp, top = 28.dp)) {
            Text(headingCase(stringResource(R.string.search_title)), style = MaterialTheme.typography.headlineLarge)
            Box(Modifier.padding(top = 14.dp, bottom = 14.dp)) { field() }
            LetterKeys(query, Modifier.focusRequester(keys), onQuery)
        }
        Box(Modifier.weight(1f).fillMaxHeight().padding(top = 28.dp)) { results() }
    }
}

@Composable
internal fun LetterKeys(query: String, modifier: Modifier = Modifier, onQuery: (String) -> Unit) {
    Column(modifier.focusGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        KEYS.chunked(KEY_COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { c ->
                    Key(Modifier.weight(1f), initialFocus = c == KEYS.first(), onClick = { onQuery(query + c) }) {
                        Text(c.toString(), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconKey(Icons.Rounded.SpaceBar, stringResource(R.string.search_key_space)) { if (query.isNotEmpty() && !query.endsWith(' ')) onQuery("$query ") }
            IconKey(Icons.AutoMirrored.Rounded.Backspace, stringResource(R.string.action_delete)) { onQuery(query.dropLast(1)) }
            IconKey(Icons.Rounded.Close, stringResource(R.string.action_clear)) { onQuery("") }
        }
    }
}

@Composable
private fun RowScope.IconKey(icon: ImageVector, label: String, onClick: () -> Unit) =
    Key(Modifier.weight(1f), onClick = onClick) { Icon(icon, label, Modifier.size(20.dp)) }

@Composable
private fun Key(modifier: Modifier, initialFocus: Boolean = false, onClick: () -> Unit, content: @Composable () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.height(36.dp).onFocusChanged { focused = it.isFocused }
            .focusSurface(RoundedCornerShape(8.dp), if (focused) Mono.Text else Mono.Elevated, initialFocus = initialFocus, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { CompositionLocalProvider(LocalContentColor provides if (focused) Mono.Black else Mono.Text, content = content) }
}

// Before anything is typed: recent searches, then genres to browse.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TvBrowse(searches: List<String>, contentPadding: PaddingValues, onPick: (String) -> Unit) {
    val mono = LocalMono.current
    val feed = mono.container.home
    val genres by feed.genres.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { feed.ensureGenres() }
    if (searches.isEmpty() && genres.isEmpty()) return MessageState(stringResource(R.string.search_empty_title), stringResource(R.string.search_empty_body), icon = Icons.Rounded.Search)
    LazyVerticalGrid(
        GridCells.Fixed(3),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 28.dp, top = 8.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (searches.isNotEmpty()) {
            item(key = "recent", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text(stringResource(R.string.search_recent), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        searches.take(10).forEach { s -> FilterChip(s, false, onLongClick = { mono.library.removeSearch(s) }) { onPick(s) } }
                        FilterChip(stringResource(R.string.action_clear), false, onClick = mono.library::clearSearches)
                    }
                }
            }
        }
        item(key = "genres", span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(R.string.home_tab_explore), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
        }
        // Unreleased has no rail entry: it sits with the things to browse, as on the phone's search page.
        item(key = "unreleased") { BrowseTile(stringResource(R.string.unreleased_title), Color.hsl(0f, 0f, 0.34f)) { mono.navigate(UnreleasedRoute) } }
        items(genres, key = { it.id }) { g ->
            // The golden angle keeps neighbouring tiles apart in hue whatever ids the catalog uses.
            BrowseTile(g.name, Color.hsl((g.id * 137.5f).mod(360f), 0.45f, 0.34f)) { mono.navigate(GenreRoute(g.id, g.name)) }
        }
    }
}

@Composable
private fun BrowseTile(name: String, color: Color, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(84.dp).focusSurface(RoundedCornerShape(10.dp), color, onClick = onClick).padding(14.dp)) {
        Text(name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
