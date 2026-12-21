package st.monochrome.app.ui.home

import androidx.compose.runtime.setValue
import st.monochrome.app.ui.theme.MonoStyle
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import st.monochrome.app.R
import st.monochrome.app.data.ExploreFeed
import st.monochrome.app.data.HomePrefs
import st.monochrome.app.data.Shelf
import st.monochrome.app.ui.LocalMono
import st.monochrome.app.ui.LocalSpotlight
import st.monochrome.app.ui.components.CardShelf
import st.monochrome.app.ui.components.Loadable
import st.monochrome.app.ui.components.MediaCard
import st.monochrome.app.ui.components.SpotlightBackdrop
import st.monochrome.app.ui.theme.headingCase

// One feed of shelves: personal rows first, then what everyone is playing.
@Composable
internal fun TvHomeScreen(contentPadding: PaddingValues) {
    val mono = LocalMono.current
    val feed = mono.container.home
    val prefs = mono.container.homePrefs
    val lib by mono.library.state.collectAsStateWithLifecycle()
    val lists by mono.playlists.state.collectAsStateWithLifecycle()
    val songs by feed.songs.collectAsStateWithLifecycle()
    val albums by feed.albums.collectAsStateWithLifecycle()
    val artists by feed.artists.collectAsStateWithLifecycle()
    val explore by feed.explore.collectAsStateWithLifecycle()
    val showSongs by prefs.flow(HomePrefs.SONGS).collectAsStateWithLifecycle()
    val showAlbums by prefs.flow(HomePrefs.ALBUMS).collectAsStateWithLifecycle()
    val showArtists by prefs.flow(HomePrefs.ARTISTS).collectAsStateWithLifecycle()
    val showJump by prefs.flow(HomePrefs.JUMP).collectAsStateWithLifecycle()
    val showPicks by prefs.flow(HomePrefs.PICKS).collectAsStateWithLifecycle()
    val picks = rememberEditorsPicks(showPicks)
    val jump = rememberJumpItems()
    val hasActivity = lib.history.isNotEmpty() || lib.liked.isNotEmpty() || lists.playlists.isNotEmpty()
    val everyone = explore[0] ?: ExploreFeed()
    val spotlight = rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(hasActivity) { if (hasActivity) feed.ensure() }
    LaunchedEffect(Unit) { feed.ensureExplore(0) }

    val personal: LazyListScope.() -> Unit = {
        if (hasActivity && showSongs && songs.visible()) shelf("songs", R.string.home_recommended_songs) {
            SongsShelf(songs, stringResource(R.string.home_songs_empty), stringResource(R.string.home_songs_failed), stringResource(R.string.home_recommended_songs), feed::refreshSongs)
        }
        if (hasActivity && showAlbums && albums.visible()) shelf("albums", R.string.home_recommended_albums) {
            AlbumsShelf(albums, stringResource(R.string.home_albums_empty), stringResource(R.string.home_albums_failed), feed::refreshAlbums)
        }
        if (hasActivity && showArtists && artists.visible()) shelf("artists", R.string.home_recommended_artists) {
            ArtistsShelf(artists, stringResource(R.string.home_artists_empty), stringResource(R.string.home_artists_failed), feed::refreshArtists)
        }
    }
    // Recommendations can take a while. If everyone's shelves are here first, they go on top so the
    // remote is not stuck above rows of placeholders and nothing moves later.
    var late by rememberSaveable { mutableStateOf(false) }
    val ready = everyone.newAlbums.items.isNotEmpty()
    LaunchedEffect(ready) { if (ready && songs.items.isEmpty()) late = true }

    CompositionLocalProvider(LocalSpotlight provides spotlight) {
        Box(Modifier.fillMaxSize()) {
            SpotlightBackdrop(spotlight.value)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                item(key = "greeting") {
                    Text(
                        headingCase(greeting()),
                        style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.padding(start = 20.dp, top = 28.dp),
                    )
                }
                if (showJump && (jump.isNotEmpty() || lib.liked.isNotEmpty())) shelf("jump", R.string.home_jump_back_in) {
                    val liked = stringResource(R.string.home_liked_songs)
                    CardShelf {
                        if (lib.liked.isNotEmpty()) item(key = "liked") {
                            MediaCard(liked, pluralStringResource(R.plurals.common_song_count, lib.liked.size, lib.liked.size), null, { mono.openCollection("liked") }) { m ->
                                Box(m.clip(MonoStyle.artShape(6.dp)).background(LikedBrush), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Favorite, null, tint = Color.White, modifier = Modifier.size(56.dp))
                                }
                            }
                        }
                        items(jump, key = { it.key }) { j -> MediaCard(j.title, j.subtitle, j.artwork, j.onClick, circle = j.circle) }
                        if (lib.recents.isNotEmpty()) item(key = "clear") {
                            ShelfAction(Icons.Rounded.Delete, stringResource(R.string.home_clear_recents), mono.library::clearRecents)
                        }
                    }
                }
                if (!late) personal()
                exploreShelves(everyone) { feed.ensureExplore(0, force = true) }
                if (late) personal()
                val chosen = (picks as? Loadable.Ready)?.value.orEmpty()
                if (showPicks && chosen.isNotEmpty()) shelf("picks", R.string.home_tab_editors_picks) {
                    CardShelf { items(chosen) { PickCard(it) } }
                }
            }
        }
    }
}

// Loading and failed rows stay so they can be retried; empty ones would only be a dead stop for the remote.
private fun Shelf<*>.visible() = items.isNotEmpty() || loading || failed || at == 0L

internal fun LazyListScope.shelf(key: String, title: Int, content: @Composable () -> Unit) = item(key = key) {
    Column {
        ShelfHeader(stringResource(title))
        content()
    }
}

internal fun LazyListScope.exploreShelves(data: ExploreFeed, retry: () -> Unit) {
    if (data.newAlbums.visible()) shelf("new", R.string.home_new_noteworthy) {
        AlbumsShelf(data.newAlbums, stringResource(R.string.home_new_empty), stringResource(R.string.home_new_failed), retry)
    }
    if (data.tracks.visible()) shelf("tracks", R.string.home_trending_tracks) {
        SongsShelf(data.tracks, stringResource(R.string.home_trending_tracks_empty), stringResource(R.string.home_trending_tracks_failed), stringResource(R.string.home_trending_tracks), retry)
    }
    if (data.albums.visible()) shelf("top", R.string.home_trending_albums) {
        AlbumsShelf(data.albums, stringResource(R.string.home_trending_albums_empty), stringResource(R.string.home_trending_albums_failed), retry)
    }
}
