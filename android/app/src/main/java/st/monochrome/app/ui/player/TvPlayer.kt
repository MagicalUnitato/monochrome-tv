package st.monochrome.app.ui.player

import st.monochrome.app.data.cover
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import st.monochrome.app.R
import st.monochrome.app.data.Track
import st.monochrome.app.data.artistLine
import st.monochrome.app.ui.LocalMono
import st.monochrome.app.ui.components.Artwork
import st.monochrome.app.ui.components.ClearButton
import st.monochrome.app.ui.components.ClearGroup
import st.monochrome.app.ui.components.LocalGlassSource
import st.monochrome.app.ui.components.glassSource
import st.monochrome.app.ui.components.rememberGlassSource
import st.monochrome.app.ui.theme.LocalAccent
import st.monochrome.app.data.PlaybackSession.Challenge

private const val HIDE_AFTER_MS = 8_000L
private val NavigationKeys = setOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight, Key.DirectionCenter, Key.Enter, Key.NumPadEnter)

@Composable
fun TvPlayer(open: Boolean, onCollapse: () -> Unit) {
    val mono = LocalMono.current
    val state by mono.player.state.collectAsStateWithLifecycle()
    val track = state.current ?: return
    var panel by rememberSaveable { mutableStateOf(Panel.Art) }
    val play = remember { FocusRequester() }
    val pane = remember { FocusRequester() }
    var keys by remember { mutableIntStateOf(0) }
    var resting by remember { mutableStateOf(false) }
    val chrome by animateFloatAsState(if (resting) 0f else 1f, tween(if (resting) 900 else 180), label = "chrome")
    // The human check borrows focus for its web view; take it back afterwards.
    val challenge by mono.container.session.challenge.collectAsStateWithLifecycle()
    val asking = challenge == Challenge.Interactive || challenge == Challenge.Failed

    LaunchedEffect(panel, asking) {
        if (asking) return@LaunchedEffect
        withFrameNanos { }
        if (panel == Panel.Art) play.requestFocus() else pane.requestFocus()
    }
    LaunchedEffect(keys, state.isPlaying, panel) {
        resting = false
        if (!state.isPlaying || panel == Panel.Queue) return@LaunchedEffect
        delay(HIDE_AFTER_MS)
        resting = true
    }
    LaunchedEffect(track.id) { runCatching { mono.container.lyrics.get(track) } }
    // Only a window flag holds off the TV screensaver; the playback wake mode does not. Dropped on pause so a still picture can sleep.
    val view = LocalView.current
    DisposableEffect(open && state.isPlaying) {
        view.keepScreenOn = open && state.isPlaying
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(!asking) { if (panel != Panel.Art) panel = Panel.Art else onCollapse() }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onPreviewKeyEvent {
                // The first press only brings the controls back. Media keys and Back always work.
                val wake = resting && it.type == KeyEventType.KeyDown && it.key in NavigationKeys
                if (it.type == KeyEventType.KeyDown) keys++
                wake
            }
            .focusProperties { onExit = { if (open) cancelFocusChange() } }.focusGroup(),
    ) {
        // The artwork is a layer of its own below the controls, so their glass never samples itself.
        val art = rememberGlassSource()
        Box(Modifier.fillMaxSize().glassSource(art)) {
            AnimatedBackdrop(track.cover, LocalAccent.current, state.isPlaying)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f))))
        }
        CompositionLocalProvider(LocalGlassSource provides art) { Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 27.dp)) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).graphicsLayer { alpha = chrome },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayingFrom(track, state, Modifier.weight(1f))
                RemoteBanner(Modifier.width(420.dp))
            }
            Crossfade(panel, Modifier.weight(1f).fillMaxWidth(), tween(260), label = "panel") { p ->
                if (p == Panel.Art) Row(Modifier.fillMaxSize().padding(bottom = 16.dp), verticalAlignment = Alignment.Bottom) {
                    Cover(track, Modifier.size(224.dp))
                    Spacer(Modifier.width(32.dp))
                    Titles(track, large = true, Modifier.weight(1f))
                } else Row(Modifier.fillMaxSize().padding(top = 8.dp, bottom = 12.dp)) {
                    Column(Modifier.width(232.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                        Cover(track, Modifier.size(208.dp))
                        Spacer(Modifier.height(18.dp))
                        Titles(track, large = false, Modifier)
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().padding(start = 28.dp).focusRequester(pane).focusGroup()) {
                        if (p == Panel.Lyrics) LyricsPanel(track) else QueuePanel()
                    }
                }
            }
            Column(Modifier.graphicsLayer { alpha = chrome }) {
                Progress(Modifier)
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f)) {
                        LikeButton(track)
                        ClearButton(onClick = { mono.showTrackMenu(track) }) { Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.action_more), tint = Color.White) }
                    }
                    Column(Modifier.width(360.dp)) { Controls(play) }
                    Row(Modifier.weight(1f), Arrangement.End, Alignment.CenterVertically) { ClearGroup(room = 0.dp) {
                        PlaybackQuickControls()
                        DevicesButton()
                        ToggleIcon(Icons.Rounded.Lyrics, stringResource(R.string.player_lyrics), panel == Panel.Lyrics) {
                            panel = if (panel == Panel.Lyrics) Panel.Art else Panel.Lyrics
                        }
                        ToggleIcon(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.player_queue), panel == Panel.Queue) {
                            panel = if (panel == Panel.Queue) Panel.Art else Panel.Queue
                        }
                    } }
                }
            }
        } }
    }
}

@Composable
private fun Cover(track: Track, modifier: Modifier) {
    AnimatedContent(track, modifier, { fadeIn(tween(500)) togetherWith fadeOut(tween(500)) }, contentKey = { it.id }, label = "cover") {
        Artwork(it.cover, Modifier.fillMaxSize(), shape = artShape)
    }
}

@Composable
private fun Titles(track: Track, large: Boolean, modifier: Modifier) {
    Column(modifier) {
        Text(
            track.title,
            style = if (large) MaterialTheme.typography.displayLarge else MaterialTheme.typography.titleLarge,
            maxLines = 1,
            modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2500),
        )
        Spacer(Modifier.height(if (large) 8.dp else 4.dp))
        Text(
            listOfNotNull(track.artistLine, track.albumTitle.takeIf { large }).joinToString(" · "),
            style = if (large) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
