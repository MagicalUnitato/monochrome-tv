import CoreText
import Foundation
import MonochromeCore
import SwiftUI

@Observable
final class UserFontStore: @unchecked Sendable {
    static let shared = UserFontStore()
    static let maxBytes = 32 * 1024 * 1024
    private static let weightAxis = NSNumber(value: 0x7767_6874)

    @ObservationIgnored private let dir: String
    @ObservationIgnored private var cache: [String: Font] = [:]
    @ObservationIgnored private var descriptors: [String: CTFontDescriptor] = [:]
    private(set) var fonts: [UserFont]
    private(set) var selected: String

    private init() {
        dir = URL.applicationSupportDirectory.appending(path: "user-fonts").path(percentEncoded: false)
        fonts = userFonts(dir: dir)
        selected = UserDefaults.standard.string(forKey: "appearance.userFont") ?? ""
    }

    var active: UserFont? {
        selected.isEmpty ? nil : fonts.first { $0.name == selected }
    }

    func select(_ name: String) {
        selected = name
        UserDefaults.standard.set(name, forKey: "appearance.userFont")
    }

    @MainActor
    func add(_ urls: [URL]) async -> Bool {
        let dir = dir
        let (names, list) = await Task.detached(priority: .userInitiated) {
            (urls.map { Self.store($0, in: dir) }, userFonts(dir: dir))
        }.value
        cache = [:]
        fonts = list
        if let last = names.compactMap({ $0 }).last { select(last) }
        return names.allSatisfy { $0 != nil }
    }

    @MainActor
    func remove(_ name: String) {
        if name == selected { select("") }
        userFontRemove(dir: dir, name: name)
        cache = [:]
        fonts = userFonts(dir: dir)
    }

    private static func store(_ url: URL, in dir: String) -> String? {
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }
        guard let size = try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize, size <= maxBytes,
              let data = try? Data(contentsOf: url),
              CTFontManagerCreateFontDescriptorFromData(data as CFData) != nil
        else { return nil }
        return userFontAdd(dir: dir, data: data)
    }

    func font(_ family: UserFont, size: CGFloat, weight: Double) -> Font? {
        let key = "\(family.name)|\(size)|\(weight)"
        if let hit = cache[key] { return hit }
        guard let face = family.faces.min(by: { abs(Double($0.weight) - weight) < abs(Double($1.weight) - weight) }),
              var descriptor = descriptor(face.path)
        else { return nil }
        if face.variable {
            let variation = [kCTFontVariationAttribute: [Self.weightAxis: NSNumber(value: weight)]] as CFDictionary
            descriptor = CTFontDescriptorCreateCopyWithAttributes(descriptor, variation)
        }
        let font = Font(CTFontCreateWithFontDescriptor(descriptor, size, nil))
        cache[key] = font
        return font
    }

    private func descriptor(_ path: String) -> CTFontDescriptor? {
        if let hit = descriptors[path] { return hit }
        let list = CTFontManagerCreateFontDescriptorsFromURL(URL(fileURLWithPath: path) as CFURL) as? [CTFontDescriptor]
        descriptors[path] = list?.first
        return list?.first
    }
}
