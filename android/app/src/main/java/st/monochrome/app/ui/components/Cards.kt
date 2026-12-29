package st.monochrome.app.ui.components

import st.monochrome.app.ui.tvLift
import st.monochrome.app.ui.focusRing
import st.monochrome.app.ui.LocalTv
import st.monochrome.app.ui.LocalSpotlight
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.LocalIndication
import st.monochrome.app.ui.tvShelf
import st.monochrome.app.data.cover
import st.monochrome.app.ui.theme.MonoStyle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import st.monochrome.app.data.Album
import st.monochrome.app.data.Artist
import st.monochrome.app.data.artistLine
import st.monochrome.app.data.type
import st.monochrome.app.data.year
import st.monochrome.app.ui.theme.Mono

@Composable
fun MediaCard(
    title: String,
    subtitle: String?,
    artwork: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 150.dp,
    circle: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    fallback: String? = null,
    art: @Composable (Modifier) -> Unit = { Artwork(artwork, it, radius = 6.dp, circle = circle, fallback = fallback) },
) {
    val tv = LocalTv.current
    val spotlight = LocalSpotlight.current
    var focused by remember { mutableStateOf(false) }
    val lift = if (tv) Modifier.tvLift(focused) {
        focused = it
        if (it && artwork != null) spotlight?.value = artwork
    } else Modifier.clip(MonoStyle.shape(8.dp))
    Column(
        modifier.width(MonoStyle.card(width)).then(lift)
            .combinedClickable(null, if (tv) null else LocalIndication.current, onLongClick = onLongClick, onClick = onClick)
            .padding(bottom = 4.dp),
        horizontalAlignment = if (circle) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        art(Modifier.focusRing(focused, if (circle) CircleShape else MonoStyle.artShape(8.dp)).fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(MonoStyle.space(10.dp)))
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = if (circle || tv) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (circle) TextAlign.Center else TextAlign.Start,
            modifier = if (focused) Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 900) else Modifier,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Mono.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

// One horizontal row of cards. The gap leaves room for the TV focus lift.
@Composable
fun CardShelf(content: LazyListScope.() -> Unit) {
    LazyRow(
        modifier = Modifier.tvShelf(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(if (LocalTv.current) 22.dp else MonoStyle.space(14.dp)),
        content = content,
    )
}

@Composable
fun AlbumCard(album: Album, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 150.dp, showArtist: Boolean = true) {
    val sub = listOfNotNull(
        if (showArtist) album.artistLine.ifBlank { null } else album.year,
        if (showArtist) null else album.typeName().takeIf { album.type?.uppercase() in setOf("SINGLE", "EP", "COMPILATION") },
    ).joinToString(" · ")
    MediaCard(album.title, sub, album.cover, onClick, modifier, width)
}

@Composable
fun ArtistCard(artist: Artist, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 130.dp) {
    MediaCard(artist.name, null, artist.avatar, onClick, modifier, width, circle = true)
}

@Composable
fun AlbumRow(albums: List<Album>, onClick: (Album) -> Unit, showArtist: Boolean = true) {
    CardShelf {
        items(albums, key = { it.id }) { AlbumCard(it, { onClick(it) }, showArtist = showArtist) }
    }
}

@Composable
fun ArtistRow(artists: List<Artist>, onClick: (Artist) -> Unit) {
    CardShelf {
        items(artists, key = { it.id }) { ArtistCard(it, { onClick(it) }) }
    }
}
