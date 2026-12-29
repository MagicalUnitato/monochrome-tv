package st.monochrome.app.ui.library

import androidx.compose.foundation.layout.aspectRatio
import st.monochrome.app.ui.components.Artwork
import st.monochrome.app.ui.components.TrackListLayout
import st.monochrome.app.ui.components.DetailActions
import st.monochrome.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import st.monochrome.app.data.artistLine
import st.monochrome.app.data.cover
import st.monochrome.app.ui.components.typeName
import st.monochrome.app.ui.LocalTv
import st.monochrome.app.ui.LocalMono
import st.monochrome.app.ui.components.DetailScaffold
import st.monochrome.app.ui.components.MessageState
import st.monochrome.app.ui.components.TrackRow
import st.monochrome.app.ui.search.ListRow
import st.monochrome.app.ui.theme.Mono

@Composable
fun CollectionScreen(kind: String, contentPadding: PaddingValues) {
    val mono = LocalMono.current
    val lib by mono.library.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val tv = LocalTv.current
    val title = when (kind) {
        "liked" -> stringResource(R.string.collection_liked_title)
        "history" -> stringResource(R.string.collection_history_title)
        else -> stringResource(R.string.collection_albums_title)
    }
    val tracks = when (kind) {
        "liked" -> lib.liked.map { it.track }
        "history" -> lib.history.map { it.track }
        else -> emptyList()
    }
    val tint = if (kind == "liked") Color(0xFF8A8A8A) else Color(0xFF4A4A4A)

    DetailScaffold(title, listState, threshold = 240, tvTint = tint) {
        TrackListLayout(listState, contentPadding, header = {
            Column(
                Modifier.fillMaxWidth()
                    .then(if (tv) Modifier else Modifier.background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.45f), Mono.Black))))
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 16.dp, top = if (tv) 8.dp else 72.dp, bottom = if (tv) 8.dp else 0.dp),
                horizontalAlignment = if (tv) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                if (tv) Artwork(tracks.firstOrNull()?.cover, Modifier.padding(bottom = 20.dp).fillMaxWidth(0.62f).aspectRatio(1f), radius = 8.dp)
                Text(title, style = if (tv) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (kind == "albums") pluralStringResource(R.plurals.common_album_count, lib.albums.size, lib.albums.size) else pluralStringResource(R.plurals.common_song_count, tracks.size, tracks.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Mono.Muted,
                )
            }
        }, actions = {
            if (tracks.isNotEmpty()) DetailActions(
                onPlay = { mono.player.play(tracks, from = title) },
                onShuffle = { mono.player.play(tracks, shuffle = true, from = title) },
                modifier = Modifier.padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            ) {
                if (kind == "history") TextButton(onClick = mono.library::clearHistory) { Text(stringResource(R.string.action_clear), color = Mono.Muted) }
            }
        }) {
            if (kind == "albums") {
                if (lib.albums.isEmpty()) item { MessageState(stringResource(R.string.collection_albums_empty_title), stringResource(R.string.collection_albums_empty_body), icon = Icons.Rounded.Album) }
                items(lib.albums, key = { it.album.id }) { s ->
                    ListRow(s.album.cover, s.album.title, "${s.album.typeName()} · ${s.album.artistLine}") { mono.open(s.album) }
                }
            } else {
                if (tracks.isEmpty()) item {
                    if (kind == "liked") MessageState(stringResource(R.string.collection_liked_empty_title), stringResource(R.string.collection_liked_empty_body), icon = Icons.Rounded.FavoriteBorder)
                    else MessageState(stringResource(R.string.collection_history_empty_title), stringResource(R.string.collection_history_empty_body), icon = Icons.Rounded.History)
                }
                itemsIndexed(tracks, key = { i, t -> if (kind == "history") "$i-${t.id}" else t.id }) { i, t ->
                    TrackRow(t, onClick = { mono.player.play(tracks, i, from = title) }, initialFocus = i == 0)
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
