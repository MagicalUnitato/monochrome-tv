import Foundation
import MonochromeCore

struct Mix: Hashable, Sendable {
    var id: String
    var title: String
    var subtitle: String
    var cover: String?
    var kind: String
    var seed: String? = nil
    var summaryArtists: [String] = []
    var summaryMore = false
}

struct MixPage: Sendable {
    var mix: Mix
    var tracks: [Track]
}

struct RadioState: Equatable, Sendable {
    let id = UUID()
    var name: String
    var seeds: [Track]
}

enum MixIds {
    static func track(_ id: String) -> String { mixId(kind: "track", id: id) }
    static func artist(_ id: String) -> String { mixId(kind: "artist", id: id) }
}

extension CoreData {
    func radioBatch(seeds: [Track], queue: [String], limit: Int) async -> [Track] {
        await core.radioBatch(seeds: seeds.map(MonochromeCore.Track.init), queueIds: queue, limit: UInt32(limit)).map(Track.init)
    }

    func radioSeeds(kind: ItemKind, id: String) async throws -> [Track] {
        try await mapped { try await self.core.radioSeeds(kind: kind.rawValue, id: id) }.map(Track.init)
    }

    func mix(_ id: String, title: String?, subtitle: String?) async throws -> MixPage {
        let p = try await mapped { try await self.core.mix(id: id, title: title, subtitle: subtitle) }
        return MixPage(mix: Mix(id: p.mix.id, title: p.mix.title, subtitle: p.mix.subtitle, cover: p.mix.cover, kind: p.mix.kind, seed: p.mix.seed, summaryArtists: p.mix.summaryArtists, summaryMore: p.mix.summaryMore), tracks: p.tracks.map(Track.init))
    }
}
