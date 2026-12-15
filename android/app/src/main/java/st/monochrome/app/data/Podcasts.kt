package st.monochrome.app.data

import java.util.Locale
import st.monochrome.core.Podcasts
import st.monochrome.core.isPodcastShow
import st.monochrome.core.isPodcastTrack

typealias PodcastShow = st.monochrome.core.PodcastShow
typealias PodcastEpisode = st.monochrome.core.PodcastEpisode
typealias PodcastGenre = st.monochrome.core.PodcastGenre
typealias PodcastShowPage = st.monochrome.core.PodcastShowPage
typealias PodcastSearch = st.monochrome.core.PodcastSearch

class PodcastsApi internal constructor(private val core: Podcasts) {
    private val country: String? get() = Locale.getDefault().country.takeIf { it.length == 2 }

    suspend fun genres(): List<PodcastGenre> = core.genres()

    suspend fun top(genre: Int?, limit: Int = 60): List<PodcastShow> = core.top(genre, country, limit.toUInt()).distinctBy { it.id }

    suspend fun search(query: String, limit: Int = 20): PodcastSearch =
        core.search(query, country, limit.toUInt()).let { r -> r.copy(shows = r.shows.distinctBy { it.id }, episodes = r.episodes.distinctBy { it.id }) }

    suspend fun show(id: String, offset: Int = 0, limit: Int = 30, oldest: Boolean = false): PodcastShowPage =
        core.show(id, offset.toUInt(), limit.toUInt(), oldest).let { p -> p.copy(episodes = p.episodes.distinctBy { it.id }) }
}

val Track.isPodcast: Boolean get() = isPodcastTrack(id)

fun isPodcastShowId(id: String): Boolean = isPodcastShow(id)
