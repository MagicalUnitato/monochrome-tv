import Foundation
import MonochromeCore
import Observation

@MainActor
@Observable
final class PartyStore {
    private(set) var state: PartyState?
    private(set) var joining = false

    @ObservationIgnored private let party: Party?
    @ObservationIgnored private let player: PlayerEngine
    @ObservationIgnored private let devices: DeviceConnect
    @ObservationIgnored private let router: Router
    @ObservationIgnored private var revision: UInt64 = 0
    @ObservationIgnored private var applying = false
    @ObservationIgnored private var scheduled = false
    @ObservationIgnored private var rested = false

    init(data: MonoData, player: PlayerEngine, devices: DeviceConnect, router: Router) {
        party = (data as? CoreData)?.core.party()
        self.player = player
        self.devices = devices
        self.router = router
        player.party = self
        router.parties = self
        player.partyEvent = { [weak self] in self?.schedule() }
        party?.setListener(listener: PartyBridge(self))
    }

    var following: Bool { state.map { !$0.isHost } ?? false }
    var ownerName: String? { party?.ownerName() }
    var returnable: String? { party?.returnable() }

    func prompt(_ id: String) -> PartyPrompt { party?.prompt(id: id) ?? .none }

    func available() async -> Bool { await party?.available() ?? false }

    func create(_ name: String) async throws {
        guard let party else { return }
        _ = try await party.create(name: name, playback: snapshot())
    }

    func join(_ id: String, nickname: String?) async throws {
        guard let party else { return }
        if state?.id != id { _ = try await party.join(id: id, nickname: nickname) }
        router.openParty()
    }

    func open(_ id: String) {
        if state?.id == id { return router.openParty() }
        guard case .none = prompt(id) else {
            router.partyInvite = Invite(id: id)
            return
        }
        guard !joining else { return }
        joining = true
        Task {
            do { try await join(id, nickname: nil) } catch { failedToJoin() }
            joining = false
        }
    }

    func failedToJoin() {
        router.showToast(String(localized: "Failed to join the party. It may have ended."))
    }

    func leave() { party?.leave() }

    func reconnect() { party?.reconnect() }

    func chat(_ text: String) -> Bool { party?.chat(text: text) ?? false }

    func typing(_ active: Bool) { party?.typing(active: active) }

    func request(_ track: Track) {
        let sent = party?.request(track: MonochromeCore.Track(track)) ?? false
        router.showToast(sent ? String(localized: "Sent to the party") : String(localized: "Reconnecting…"))
    }

    func accept(_ request: PartyRequest) {
        guard let track = party?.accept(requestId: request.id).map(Track.init) else { return }
        player.addToQueue(track)
        router.showToast(String(localized: "Added \"\(track.title)\" to queue"))
    }

    func blocked() -> Bool {
        guard following, !applying else { return false }
        router.showToast(String(localized: "The host controls the music. You can request songs instead."))
        return true
    }

    func waiting() -> Bool {
        guard let state, !state.isHost, !state.playing else { return false }
        router.showToast(state.track == nil ? String(localized: "Waiting for the host to play something") : String(localized: "The host paused the music"))
        return true
    }

    private func schedule() {
        guard state != nil, !scheduled else { return }
        scheduled = true
        DispatchQueue.main.async { [weak self] in
            MainActor.assumeIsolated {
                self?.scheduled = false
                self?.sync()
            }
        }
    }

    fileprivate func onState(_ next: PartyState?, _ revision: UInt64) {
        guard revision > self.revision else { return }
        self.revision = revision
        let was = following
        state = next
        guard following != was else { return }
        rested = false
        if following { devices.endCast() }
        applying = true
        player.followChanged()
        applying = false
        if following { schedule() }
    }

    fileprivate func onEnded() {
        router.showToast(String(localized: "The host has ended the listening party."))
    }

    fileprivate func sync() {
        guard state != nil, let party else { return }
        let actions = party.step(playback: snapshot())
        applying = true
        actions.forEach(perform)
        applying = false
    }

    private func perform(_ action: PartyAction) {
        rested = false
        switch action {
        case .load(let track, let position, let play):
            player.load([Track(track)], at: 0, ms: position * 1000, play: play, shuffle: false, repeat: .off)
        case .pause:
            rested = player.ended
            player.pause()
        case .resume:
            player.resume()
        case .seek(let position):
            let again = player.ended
            player.seek(to: position * 1000)
            if again { player.resume() }
        }
    }

    private func snapshot() -> PartyPlayback {
        if let r = devices.remote, r.track != nil {
            let waiting = devices.casting.map { $0.connecting || $0.buffering } ?? false
            return PartyPlayback(track: r.track, queue: r.queue, index: r.index, position: devices.remotePosition(r), duration: r.duration, playing: r.playing, buffering: waiting, failed: false)
        }
        guard let track = player.currentTrack else {
            return PartyPlayback(track: nil, queue: [], index: 0, position: 0, duration: 0, playing: false, buffering: false, failed: false)
        }
        return PartyPlayback(
            track: MonochromeCore.Track(track),
            queue: player.items.map { MonochromeCore.Track($0.track) },
            index: UInt32(max(0, player.index)),
            position: player.positionMs() / 1000,
            duration: Double(player.durationMs) / 1000,
            playing: player.playWhenReady || (following && player.ended && !rested),
            buffering: player.buffering,
            failed: player.error != nil
        )
    }
}

extension Router {
    func openParty() {
        if paths[tab]?.last == .party {
            playerExpanded = false
        } else {
            open(.party)
        }
    }
}

private final class PartyBridge: PartyListener, @unchecked Sendable {
    private weak var owner: PartyStore?

    init(_ owner: PartyStore) { self.owner = owner }

    func onParty(state: PartyState?, revision: UInt64) {
        DispatchQueue.main.async { [weak owner] in MainActor.assumeIsolated { owner?.onState(state, revision) } }
    }

    func onPartyEnded() {
        DispatchQueue.main.async { [weak owner] in MainActor.assumeIsolated { owner?.onEnded() } }
    }

    func onPartySync() {
        DispatchQueue.main.async { [weak owner] in MainActor.assumeIsolated { owner?.sync() } }
    }
}
