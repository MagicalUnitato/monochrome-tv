import Foundation

func formatTotalDuration(_ ms: Int64) -> String {
    let minutes = Int((Double(ms) / 60000).rounded())
    if minutes >= 60 { return String(localized: "\(minutes / 60) hr \(minutes % 60) min", comment: "Total length of an album or playlist, hours and minutes. Short.") }
    return String(localized: "\(max(minutes, 1)) min", comment: "Total length of an album or playlist in minutes. Short.")
}

func songCount(_ n: Int) -> String {
    String(localized: "\(n) songs", comment: "Number of songs, e.g. in a subtitle. Short.")
}

func trackCount(_ n: Int) -> String {
    String(localized: "\(n) tracks", comment: "Number of tracks, e.g. in a subtitle. Short.")
}

func albumCount(_ n: Int) -> String {
    String(localized: "\(n) albums", comment: "Number of albums, e.g. in a subtitle. Short.")
}

func playlistCount(_ n: Int) -> String {
    String(localized: "\(n) playlists", comment: "Number of playlists, e.g. in a subtitle. Short.")
}

func playCount(_ n: Int) -> String {
    String(localized: "\(n) plays", comment: "How many times a track was played (scrobble count). Short.")
}
