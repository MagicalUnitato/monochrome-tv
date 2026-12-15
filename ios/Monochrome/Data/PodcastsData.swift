import Foundation
import MonochromeCore

struct PodcastGenre: Hashable, Identifiable, Sendable {
    var id: Int
    var name: String
}

struct PodcastShow: Hashable, Identifiable, Sendable {
    var id: String
    var title: String
    var author: String?
    var image: String?
    var description: String?
    var explicit: Bool
    var categories: [String]
    var episodeCount: Int
}

struct PodcastEpisode: Hashable, Identifiable, Sendable {
    var id: String
    var title: String
    var description: String?
    var published: Date?
    var durationMs: Int64
    var image: String?
    var explicit: Bool
    var showTitle: String?
    var track: Track
}

struct PodcastShowPage: Sendable {
    var show: PodcastShow
    var episodes: [PodcastEpisode]
    var total: Int
}

struct PodcastResults: Sendable {
    var shows: [PodcastShow]
    var episodes: [PodcastEpisode]

    var isEmpty: Bool { shows.isEmpty && episodes.isEmpty }
}

protocol PodcastsData: AnyObject, Sendable {
    func podcastGenres() async throws -> [PodcastGenre]
    func topPodcasts(genre: Int?) async throws -> [PodcastShow]
    func searchPodcasts(_ query: String) async throws -> PodcastResults
    func podcastShow(_ id: String, offset: Int, oldest: Bool) async throws -> PodcastShowPage
}

enum PodcastLimits {
    static let top = 60
    static let search = 20
    static let page = 30
}

func isPodcastShowId(_ id: String) -> Bool { MonochromeCore.isPodcastShow(id: id) }

func isPodcastTrackId(_ id: String) -> Bool { MonochromeCore.isPodcastTrack(id: id) }

private var podcastCountry: String? {
    guard let r = Locale.current.region?.identifier, r.count == 2 else { return nil }
    return r
}

extension CoreData: PodcastsData {
    func podcastGenres() async throws -> [PodcastGenre] {
        try await mapped { try await self.core.podcasts().genres() }.map(PodcastGenre.init)
    }

    func topPodcasts(genre: Int?) async throws -> [PodcastShow] {
        try await mapped { try await self.core.podcasts().top(genre: genre.map(Int32.init), country: podcastCountry, limit: UInt32(PodcastLimits.top)) }.map(PodcastShow.init)
    }

    func searchPodcasts(_ query: String) async throws -> PodcastResults {
        let r = try await mapped { try await self.core.podcasts().search(query: query, country: podcastCountry, limit: UInt32(PodcastLimits.search)) }
        return PodcastResults(shows: r.shows.map(PodcastShow.init), episodes: r.episodes.map(PodcastEpisode.init))
    }

    func podcastShow(_ id: String, offset: Int, oldest: Bool) async throws -> PodcastShowPage {
        let p = try await mapped { try await self.core.podcasts().show(id: id, offset: UInt32(offset), limit: UInt32(PodcastLimits.page), oldest: oldest) }
        return PodcastShowPage(show: PodcastShow(p.show), episodes: p.episodes.map(PodcastEpisode.init), total: Int(p.total))
    }
}

extension PodcastGenre {
    init(_ g: MonochromeCore.PodcastGenre) { self.init(id: Int(g.id), name: g.name) }
}

extension PodcastShow {
    init(_ s: MonochromeCore.PodcastShow) {
        self.init(
            id: s.id, title: s.title, author: s.author, image: s.image, description: s.description,
            explicit: s.explicit, categories: s.categories, episodeCount: Int(s.episodeCount)
        )
    }
}

extension PodcastEpisode {
    init(_ e: MonochromeCore.PodcastEpisode) {
        self.init(
            id: e.id, title: e.title, description: e.description, published: e.publishedMs.map { Date(timeIntervalSince1970: Double($0) / 1000) },
            durationMs: e.durationS * 1000, image: e.image ?? e.track.artwork, explicit: e.explicit, showTitle: e.showTitle, track: Track(e.track)
        )
    }
}

extension AppModel {
    var podcasts: PodcastsData? { data as? PodcastsData }
}
