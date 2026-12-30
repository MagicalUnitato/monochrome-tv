package st.monochrome.app.ui.podcast

import st.monochrome.app.ui.tvAnchor
import st.monochrome.app.ui.components.TrackListLayout
import st.monochrome.app.ui.components.DetailActions
import st.monochrome.app.ui.components.HeaderBackdrop
import st.monochrome.app.data.CoverArt
import st.monochrome.app.data.cover
import st.monochrome.app.ui.components.PodcastMenuButton
import st.monochrome.app.ui.theme.monoShadow
import st.monochrome.app.ui.theme.MonoStyle
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import st.monochrome.app.R
import st.monochrome.app.data.PodcastEpisode
import st.monochrome.app.data.PodcastShowPage
import st.monochrome.app.data.PodcastsApi
import st.monochrome.app.i18n.UiText
import st.monochrome.app.ui.LocalTv
import st.monochrome.app.ui.LocalMono
import st.monochrome.app.ui.components.Artwork
import st.monochrome.app.ui.components.DetailScaffold
import st.monochrome.app.ui.components.ExplicitBadge
import st.monochrome.app.ui.components.Loadable
import st.monochrome.app.ui.components.LoadingState
import st.monochrome.app.ui.components.MessageState
import st.monochrome.app.ui.components.formatLongDuration
import st.monochrome.app.ui.theme.LocalAccent
import st.monochrome.app.ui.theme.Mono
import st.monochrome.app.ui.theme.rememberAccent

private const val PAGE = 30

class PodcastShowViewModel(private val api: PodcastsApi, private val id: String) : ViewModel() {
    private val _state = MutableStateFlow<Loadable<PodcastShowPage>>(Loadable.Loading)
    val state = _state.asStateFlow()
    val loadingMore = MutableStateFlow(false)
    val oldest = MutableStateFlow(false)
    private var job: Job? = null

    init { load() }

    fun load() {
        job?.cancel()
        loadingMore.value = false
        if (_state.value !is Loadable.Ready) _state.value = Loadable.Loading
        val sort = oldest.value
        job = viewModelScope.launch {
            _state.value = try {
                Loadable.Ready(api.show(id, 0, PAGE, sort))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Loadable.Failed(UiText.Res(R.string.podcast_load_failed))
            }
        }
    }

    fun toggleSort() {
        oldest.value = !oldest.value
        load()
    }

    fun loadMore() {
        val page = (_state.value as? Loadable.Ready)?.value ?: return
        if (loadingMore.value || job?.isActive == true || page.episodes.size >= page.total) return
        loadingMore.value = true
        val sort = oldest.value
        job = viewModelScope.launch {
            try {
                val next = api.show(id, page.episodes.size, PAGE, sort)
                val seen = page.episodes.mapTo(HashSet()) { it.id }
                val added = next.episodes.filter { it.id !in seen }
                _state.value = Loadable.Ready(page.copy(episodes = page.episodes + added, total = if (added.isEmpty()) page.episodes.size.toLong() else next.total))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            } finally {
                loadingMore.value = false
            }
        }
    }
}

@Composable
fun PodcastShowScreen(id: String, contentPadding: PaddingValues) {
    val mono = LocalMono.current
    val vm: PodcastShowViewModel = viewModel(key = "podcast-$id") { PodcastShowViewModel(mono.container.podcasts, id) }
    val state by vm.state.collectAsStateWithLifecycle()
    val loadingMore by vm.loadingMore.collectAsStateWithLifecycle()
    val oldest by vm.oldest.collectAsStateWithLifecycle()
    when (val s = state) {
        Loadable.Loading -> LoadingState()
        is Loadable.Failed -> Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.Center) {
            MessageState(s.message, stringResource(R.string.error_check_connection), action = stringResource(R.string.action_retry), onAction = vm::load)
        }
        is Loadable.Ready -> ShowContent(s.value, loadingMore, oldest, contentPadding, vm::toggleSort, vm::loadMore)
    }
}

@Composable
internal fun ShowContent(page: PodcastShowPage, loadingMore: Boolean, oldest: Boolean, contentPadding: PaddingValues, toggleSort: () -> Unit, loadMore: () -> Unit) {
    val mono = LocalMono.current
    val show = page.show
    val image = CoverArt.of(show.image, album = show.id)
    val accent by rememberAccent(image)
    val player by mono.player.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val tracks = page.episodes.map { it.track }
    val latest = page.episodes.firstOrNull()
    val playingLatest = latest != null && player.current?.id == latest.id
    var expanded by rememberSaveable { mutableStateOf(false) }

    CompositionLocalProvider(LocalAccent provides accent) {
        DetailScaffold(show.title, listState, threshold = 700, actions = { PodcastMenuButton(show) }) {
            TrackListLayout(listState, contentPadding, header = {
                Box(Modifier.fillMaxWidth()) {
                    HeaderBackdrop(image, accent)
                    Column(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(top = if (LocalTv.current) 8.dp else 64.dp, start = 24.dp, end = 24.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Artwork(
                            image,
                            (if (LocalTv.current) Modifier.fillMaxWidth(0.62f) else Modifier.fillMaxWidth(0.6f)).aspectRatio(1f).monoShadow(24.dp, MonoStyle.artShape(8.dp), accent),
                            radius = 8.dp,
                        )
                        Spacer(Modifier.height(24.dp))
                        Text(show.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        show.author?.let {
                            Spacer(Modifier.height(6.dp))
                            Text(it, style = MaterialTheme.typography.titleMedium, color = accent, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            listOfNotNull(
                                show.categories.firstOrNull(),
                                pluralStringResource(R.plurals.podcast_episode_count, page.total.toInt(), page.total.toInt()).takeIf { page.total > 0 },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Mono.Muted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }, actions = {
                DetailActions(
                    onPlay = if (latest != null) { { if (playingLatest) mono.player.toggle() else mono.player.play(tracks, 0, from = show.title) } } else null,
                    playing = playingLatest && player.playWhenReady,
                    tint = accent,
                    playText = stringResource(if (oldest) R.string.podcast_play_first else R.string.podcast_play_latest),
                ) {
                    if (show.explicit) ExplicitBadge(Modifier.padding(start = 4.dp))
                    val sortLabel = stringResource(if (oldest) R.string.podcast_sort_oldest else R.string.podcast_sort_newest)
                    TextButton(onClick = toggleSort) {
                        Icon(Icons.Rounded.SwapVert, null, tint = Mono.Muted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(sortLabel, style = MaterialTheme.typography.labelLarge, color = Mono.Muted)
                    }
                    // The TV page has no top bar for DetailScaffold's actions, so the menu sits with the other buttons.
                    if (LocalTv.current) PodcastMenuButton(show)
                }
            }) {
                show.description?.let { d ->
                    item(key = "about") {
                        Text(
                            d,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Mono.Muted,
                            maxLines = if (expanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().animateContentSize().clickable { expanded = !expanded }.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                }
                itemsIndexed(page.episodes, key = { _, e -> e.id }) { i, e ->
                    EpisodeRow(e, initialFocus = i == 0) { mono.player.play(tracks, i, from = show.title) }
                }
                if (page.episodes.size < page.total) item(key = "more") {
                    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                        if (loadingMore) CircularProgressIndicator(color = Mono.Muted, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                        else TextButton(onClick = loadMore) { Text(stringResource(R.string.podcast_load_more), color = Mono.Muted, style = MaterialTheme.typography.labelLarge) }
                    }
                }
                item(key = "end") { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EpisodeRow(episode: PodcastEpisode, showShow: Boolean = false, initialFocus: Boolean = false, onClick: () -> Unit) {
    val mono = LocalMono.current
    val player by mono.player.state.collectAsStateWithLifecycle()
    val current = player.current?.id == episode.id
    val locale = LocalConfiguration.current.locales[0]
    val date = episode.publishedMs?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    }
    val duration = formatLongDuration(episode.durationS * 1000).takeIf { episode.durationS > 0 }
    val meta = listOfNotNull(episode.showTitle.takeIf { showShow }, date, duration).joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().tvAnchor(initialFocus)
            .combinedClickable(onClick = onClick, onLongClick = { mono.showTrackMenu(episode.track) })
            .padding(start = 20.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(episode.track.cover, Modifier.size(56.dp), radius = 4.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                episode.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (current) LocalAccent.current else Mono.Text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (episode.explicit) ExplicitBadge()
                Text(meta, style = MaterialTheme.typography.bodySmall, color = Mono.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            episode.description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Mono.Faint, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        IconButton(onClick = { mono.showTrackMenu(episode.track) }) {
            Icon(Icons.Rounded.MoreVert, stringResource(R.string.action_more), tint = Mono.Muted)
        }
    }
}
