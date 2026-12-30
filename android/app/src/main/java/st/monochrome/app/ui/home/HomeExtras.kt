package st.monochrome.app.ui.home

import st.monochrome.app.ui.components.GlassPage
import st.monochrome.app.ui.components.GlassTop
import androidx.compose.ui.unit.Dp
import st.monochrome.app.ui.components.MediaCard
import st.monochrome.app.ui.LocalTv
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import st.monochrome.app.data.EditorPick
import st.monochrome.app.data.ExploreFeed
import st.monochrome.app.data.HomePrefs
import st.monochrome.app.ui.LocalMono
import st.monochrome.app.ui.components.Artwork
import st.monochrome.app.ui.components.Loadable
import st.monochrome.app.ui.components.LoadingState
import st.monochrome.app.ui.components.MessageState
import androidx.compose.ui.res.stringResource
import st.monochrome.app.R

@Composable
internal fun rememberEditorsPicks(active: Boolean): Loadable<List<EditorPick>> {
    val mono = LocalMono.current
    val shuffle by mono.container.homePrefs.flow(HomePrefs.SHUFFLE).collectAsStateWithLifecycle()
    var state by remember { mutableStateOf<Loadable<List<EditorPick>>>(Loadable.Loading) }
    var loaded by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(active, shuffle) {
        if (!active || loaded == shuffle) return@LaunchedEffect
        state = runCatching { mono.container.pages.editorsPicks() }
            .map { Loadable.Ready(if (shuffle) it.shuffled() else it) }
            .getOrElse { Loadable.Failed(mono.str(R.string.home_picks_failed)) }
        if (state is Loadable.Ready) loaded = shuffle
    }
    return state
}

internal fun LazyListScope.editorsPicks(state: Loadable<List<EditorPick>>) {
    item(key = "picksHeader") { ShelfHeader(stringResource(R.string.home_tab_editors_picks)) }
    when (state) {
        Loadable.Loading -> item(key = "picksLoading") { LoadingState(Modifier.height(200.dp)) }
        is Loadable.Failed -> item(key = "picksFailed") { Placeholder(state.message) }
        is Loadable.Ready -> if (state.value.isEmpty()) {
            item(key = "picksEmpty") { Placeholder(stringResource(R.string.home_picks_empty)) }
        } else {
            state.value.chunked(2).forEachIndexed { i, pair ->
                item(key = "picks$i") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        pair.forEach { PickCard(it, Modifier.weight(1f), Dp.Unspecified) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun PickCard(pick: EditorPick, modifier: Modifier = Modifier, width: Dp = 150.dp) {
    val mono = LocalMono.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val circle = pick.kind == "artist"
    MediaCard(
        pick.title,
        listOfNotNull(pick.subtitle.ifBlank { null }, pick.year).joinToString(" · "),
        pick.artwork,
        onClick = {
            if (pick.kind == "playlist") mono.openPlaylist(pick.id)
            else if (!busy) {
                busy = true
                scope.launch {
                    val id = runCatching { mono.container.pages.resolvePick(pick) }.getOrNull()
                    busy = false
                    when {
                        id == null -> mono.toast(mono.str(R.string.home_pick_not_found))
                        circle -> mono.openArtist(id)
                        else -> mono.openAlbum(id)
                    }
                }
            }
        },
        modifier = modifier,
        width = width,
        circle = circle,
    ) { m ->
        Box(m, contentAlignment = Alignment.Center) {
            Artwork(pick.artwork, Modifier.fillMaxSize(), radius = 6.dp, circle = circle)
            if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
fun GenreScreen(id: Int, name: String, contentPadding: PaddingValues) {
    val mono = LocalMono.current
    val feed = mono.container.home
    val explore by feed.explore.collectAsStateWithLifecycle()
    val data = explore[id] ?: ExploreFeed()
    val failed = data.newAlbums.failed && data.tracks.failed && data.albums.failed
    val empty = !data.newAlbums.loading && !data.tracks.loading && !data.albums.loading && data.newAlbums.at != 0L &&
        data.newAlbums.items.isEmpty() && data.tracks.items.isEmpty() && data.albums.items.isEmpty()

    val tv = LocalTv.current

    LaunchedEffect(id) { feed.ensureExplore(id) }

    GlassPage(name) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            item(key = "bar") {
                GlassTop()
            }
            when {
                failed -> item(key = "failed") {
                    MessageState(stringResource(R.string.home_genre_failed), action = stringResource(R.string.action_retry), onAction = { feed.ensureExplore(id, force = true) })
                }
                empty -> item(key = "empty") { MessageState(stringResource(R.string.home_genre_empty), icon = Icons.Rounded.MusicNote) }
                tv -> exploreShelves(data) { feed.ensureExplore(id, force = true) }
                else -> {
                    item(key = "newHeader") { ShelfHeader(stringResource(R.string.home_new_noteworthy)) }
                    item(key = "new") { AlbumsShelf(data.newAlbums, stringResource(R.string.home_new_empty), stringResource(R.string.home_new_failed)) }
                    item(key = "tracksHeader") { ShelfHeader(stringResource(R.string.home_trending_tracks)) }
                    item(key = "tracks") { SongsShelf(data.tracks, stringResource(R.string.home_trending_tracks_empty), stringResource(R.string.home_trending_tracks_failed), name) }
                    item(key = "topHeader") { ShelfHeader(stringResource(R.string.home_trending_albums)) }
                    item(key = "top") { AlbumsShelf(data.albums, stringResource(R.string.home_trending_albums_empty), stringResource(R.string.home_trending_albums_failed)) }
                }
            }
            item(key = "end") { Spacer(Modifier.height(24.dp)) }
        }
    }
}
