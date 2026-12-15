import MonochromeCore
import SwiftUI
import UIKit

struct ThemeStudioScreen: View {
    @Environment(AppModel.self) private var model
    @Environment(PlayerEngine.self) private var player
    @Environment(Router.self) private var router
    @State private var importing = false
    private let columns = [GridItem(.adaptive(minimum: 96), spacing: 12)]

    var body: some View {
        let store = CustomThemeStore.shared
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                ThemePreviewCard(spec: store.active, active: store.isActive)
                    .padding(.horizontal, 20)
                    .padding(.top, 12)
                HStack(spacing: 10) {
                    ShareLink(item: URL(string: store.link) ?? URL(string: "https://monochrome.st")!, subject: Text(store.active.name)) {
                        Label("Share", systemImage: "square.and.arrow.up")
                            .mono(.labelLarge)
                            .foregroundStyle(Mono.onText)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 9)
                            .background(Mono.text, in: Capsule())
                    }
                    Menu {
                        Button("Copy theme code", systemImage: "doc.on.doc") { copy(store.code, String(localized: "Theme code copied")) }
                        Button("Copy theme link", systemImage: "link") { copy(store.link, String(localized: "Theme link copied")) }
                        Button("Copy JSON", systemImage: "curlybraces") { copy(store.json, String(localized: "Theme JSON copied")) }
                    } label: {
                        Label("Copy", systemImage: "doc.on.doc")
                            .mono(.labelLarge)
                            .foregroundStyle(Mono.text)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 9)
                            .background(Mono.elevated, in: Capsule())
                    }
                    Button { importing = true } label: {
                        Label("Import", systemImage: "square.and.arrow.down")
                            .mono(.labelLarge)
                            .foregroundStyle(Mono.text)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 9)
                            .background(Mono.elevated, in: Capsule())
                    }
                    .buttonStyle(PressStyle())
                }
                .padding(.horizontal, 20)
                .padding(.top, 14)

                header("Gallery")
                LazyVGrid(columns: columns, spacing: 14) {
                    ForEach(store.presets) { spec in
                        SpecTile(spec: spec, selected: store.isActive && store.active == spec) { apply(spec) }
                    }
                }
                .padding(.horizontal, 20)

                header("My themes")
                if store.saved.isEmpty {
                    Text("Themes you save or import appear here.")
                        .mono(.bodyMedium)
                        .foregroundStyle(Mono.muted)
                        .padding(.horizontal, 20)
                } else {
                    VStack(spacing: 0) {
                        ForEach(store.saved) { spec in
                            SavedThemeRow(spec: spec, selected: store.isActive && store.active == spec, apply: { apply(spec) }, delete: {
                                withAnimation { store.delete(spec) }
                            })
                        }
                    }
                }

                header("Edit theme")
                ThemeEditor(refresh: refreshAccent)
                Color.clear.frame(height: 32)
            }
        }
        .background(Mono.black)
        .nativeNav("Custom themes")
        .sheet(isPresented: $importing) {
            ThemeImportSheet { spec in
                CustomThemeStore.shared.install(spec)
                refreshAccent()
                router.showToast(String(localized: "Theme imported"))
            }
            .presentationDetents([.medium])
            .sheetChrome()
        }
    }

    private func apply(_ spec: ThemeSpec) {
        withAnimation(.easeInOut(duration: 0.25)) { CustomThemeStore.shared.apply(spec) }
        refreshAccent()
    }

    private func copy(_ text: String, _ toast: String) {
        UIPasteboard.general.string = text
        router.showToast(toast)
    }

    private func refreshAccent() {
        let art = player.currentTrack?.artwork
        Task { await model.updateAccent(for: art) }
    }

    private func header(_ text: LocalizedStringKey) -> some View {
        ThemeSectionTitle(text: text)
    }
}

struct ThemeSectionTitle: View {
    let text: LocalizedStringKey

    var body: some View {
        Text(text)
            .font(.system(size: 11, weight: .bold))
            .tracking(0.8)
            .textCase(.uppercase)
            .foregroundStyle(Mono.muted)
            .padding(.horizontal, 20)
            .padding(.top, 28)
            .padding(.bottom, 12)
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}

private struct ThemePreviewCard: View {
    let spec: ThemeSpec
    let active: Bool

    var body: some View {
        let s = spec.swatch
        HStack(spacing: 14) {
            ZStack {
                s[0]
                VStack(alignment: .leading, spacing: 6) {
                    Capsule().fill(s[2]).frame(width: 34, height: 5)
                    Capsule().fill(s[2].opacity(0.5)).frame(width: 24, height: 5)
                    Circle().fill(s[3]).frame(width: 14, height: 14)
                }
            }
            .frame(width: 64, height: 64)
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(Mono.line, lineWidth: 1))
            VStack(alignment: .leading, spacing: 3) {
                Text(spec.name).mono(.titleLarge).foregroundStyle(Mono.text).lineLimit(1)
                if !spec.author.isEmpty {
                    Text("By \(spec.author)").mono(.bodyMedium).foregroundStyle(Mono.muted).lineLimit(1)
                }
                Text(active ? "Active" : "Not active — pick a theme or edit below to use it")
                    .mono(.labelMedium)
                    .foregroundStyle(active ? Mono.defaultAccent : Mono.muted)
            }
            Spacer(minLength: 0)
        }
    }
}

private struct SpecTile: View {
    let spec: ThemeSpec
    let selected: Bool
    let action: () -> Void

    var body: some View {
        let s = spec.swatch
        Button(action: action) {
            VStack(spacing: 8) {
                ZStack {
                    s[0]
                    HStack(spacing: 6) {
                        Text("Aa").font(.system(size: 20, weight: .bold)).foregroundStyle(s[2])
                        Circle().fill(s[3]).frame(width: 10, height: 10)
                    }
                }
                .frame(height: 64)
                .overlay(alignment: .bottom) {
                    HStack(spacing: 0) { ForEach(0..<4, id: \.self) { s[$0] } }.frame(height: 6)
                }
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).strokeBorder(selected ? Mono.text : Mono.line, lineWidth: selected ? 2 : 1))
                Text(spec.name).mono(.labelMedium).foregroundStyle(selected ? Mono.text : Mono.muted).lineLimit(1)
            }
        }
        .buttonStyle(PressStyle(scale: 0.96))
        .accessibilityLabel(spec.name)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

private struct SavedThemeRow: View {
    let spec: ThemeSpec
    let selected: Bool
    let apply: () -> Void
    let delete: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            Button(action: apply) {
                HStack(spacing: 12) {
                    HStack(spacing: 0) { ForEach(0..<4, id: \.self) { spec.swatch[$0] } }
                        .frame(width: 44, height: 28)
                        .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 6, style: .continuous).strokeBorder(Mono.line, lineWidth: 1))
                    VStack(alignment: .leading, spacing: 1) {
                        Text(spec.name).mono(.titleSmall).foregroundStyle(Mono.text).lineLimit(1)
                        if !spec.author.isEmpty {
                            Text("By \(spec.author)").mono(.bodySmall).foregroundStyle(Mono.muted).lineLimit(1)
                        }
                    }
                    Spacer(minLength: 0)
                    if selected {
                        Image(systemName: "checkmark").font(.system(size: 14, weight: .bold)).foregroundStyle(Mono.text)
                    }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(PressStyle(scale: 0.98))
            .accessibilityLabel(spec.name)
            .accessibilityAddTraits(selected ? .isSelected : [])
            IconButton(icon: "trash", size: 16, color: Mono.muted, action: delete)
                .accessibilityLabel("Delete theme")
        }
        .padding(.leading, 20)
        .padding(.trailing, 8)
        .padding(.vertical, 4)
    }
}

private struct ThemeImportSheet: View {
    let onImport: (ThemeSpec) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""
    @State private var failed = false

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 12) {
                Text("Paste a theme code (MT1.…), a theme link or theme JSON.")
                    .mono(.bodyMedium)
                    .foregroundStyle(Mono.muted)
                TextField("MT1.…", text: $text, axis: .vertical)
                    .lineLimit(3...8)
                    .font(.system(size: 14, design: .monospaced))
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .foregroundStyle(Mono.text)
                    .padding(12)
                    .background(Mono.elevated, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .onChange(of: text) { failed = false }
                if failed {
                    Text("That isn't a valid theme.").mono(.labelMedium).foregroundStyle(Mono.error)
                }
                PillButton(title: String(localized: "Import theme"), filled: true) {
                    guard let spec = CustomThemeStore.shared.decode(text) else { failed = true; return }
                    onImport(spec)
                    dismiss()
                }
                .disabled(text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                Spacer()
            }
            .padding(20)
            .navigationTitle("Import theme")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
            }
            .sheetBarBackground()
        }
        .onAppear {
            guard text.isEmpty, UIPasteboard.general.hasStrings, let s = UIPasteboard.general.string, s.contains("MT1.") else { return }
            text = s
        }
    }
}

private struct ThemeEditor: View {
    let refresh: () -> Void
    @Environment(Router.self) private var router

    var body: some View {
        let store = CustomThemeStore.shared
        let spec = store.active
        VStack(alignment: .leading, spacing: 0) {
            EditorTextField(title: "Name", value: spec.name) { v in store.edit { $0.name = v } }
            EditorTextField(title: "Author", value: spec.author) { v in store.edit { $0.author = v } }
            picker("Scheme", value: spec.scheme, options: [("dark", "Dark"), ("light", "Light")]) { v in store.edit { $0.scheme = v } }

            ThemeSectionTitle(text: "Colors")
            ForEach(ThemeColorKey.allCases) { key in
                ThemeColorRow(key: key, value: key.get(spec.colors)) { hex in
                    store.edit { key.set(&$0.colors, hex) }
                    if key == .accent { refresh() }
                }
            }

            ThemeSectionTitle(text: "Fonts")
            EditorTextField(title: "Body font", value: spec.fonts.body, placeholder: "Inter", commitOnSubmit: true) { v in store.edit { $0.fonts.body = v } }
            EditorTextField(title: "Display font", value: spec.fonts.display, placeholder: "Same as body", commitOnSubmit: true) { v in store.edit { $0.fonts.display = v } }
            Text("Any family from Google Fonts, e.g. Space Grotesk.")
                .mono(.bodySmall)
                .foregroundStyle(Mono.muted)
                .padding(.horizontal, 20)
                .padding(.top, 4)

            ThemeSectionTitle(text: "Scale")
            slider("Text size", value: spec.scale.text, range: 0.8...1.4, step: 0.05) { v in store.edit { $0.scale.text = v } }
            slider("Font weight", value: spec.scale.weight, range: 0.8...1.3, step: 0.05) { v in store.edit { $0.scale.weight = v } }
            slider("Corner radius", value: spec.scale.radius, range: 0...2.5, step: 0.1) { v in store.edit { $0.scale.radius = v } }
            slider("Spacing", value: spec.scale.density, range: 0.7...1.4, step: 0.05) { v in store.edit { $0.scale.density = v } }

            ThemeSectionTitle(text: "Layout")
            picker("Covers", value: spec.layout.covers, options: [("rounded", "Rounded"), ("square", "Square"), ("circle", "Circle")]) { v in store.edit { $0.layout.covers = v } }
            picker("Cards", value: spec.layout.cards, options: [("small", "Small"), ("medium", "Medium"), ("large", "Large")]) { v in store.edit { $0.layout.cards = v } }
            picker("Player", value: spec.layout.player, options: [("floating", "Floating"), ("docked", "Docked"), ("minimal", "Minimal")]) { v in store.edit { $0.layout.player = v } }
            picker("Headings", value: spec.layout.headings, options: [("normal", "Normal"), ("upper", "Upper"), ("lower", "Lower")]) { v in store.edit { $0.layout.headings = v } }

            ThemeSectionTitle(text: "Effects")
            toggle("Blur", "Translucent glass bars and controls", isOn: spec.effects.blur) { v in store.edit { $0.effects.blur = v } }
            toggle("Shadows", "Drop shadows under covers and popups", isOn: spec.effects.shadows) { v in store.edit { $0.effects.shadows = v } }
            toggle("Borders", "Outlines and dividers", isOn: spec.effects.borders) { v in store.edit { $0.effects.borders = v } }
            slider("Glow", value: spec.effects.glow, range: 0...1, step: 0.05) { v in store.edit { $0.effects.glow = v } }

            HStack(spacing: 10) {
                PillButton(title: String(localized: "Save to My themes"), icon: "square.and.arrow.down.on.square", filled: true) {
                    store.save(store.active)
                    router.showToast(String(localized: "Saved to My themes"))
                }
                PillButton(title: String(localized: "Reset")) {
                    withAnimation(.easeInOut(duration: 0.25)) { store.reset() }
                    refresh()
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 28)
        }
    }

    private func picker(_ title: LocalizedStringKey, value: String, options: [(String, LocalizedStringKey)], set: @escaping @Sendable (String) -> Void) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title).mono(.titleSmall).foregroundStyle(Mono.text)
            Picker(title, selection: Binding(get: { value }, set: set)) {
                ForEach(options, id: \.0) { Text($0.1).tag($0.0) }
            }
            .pickerStyle(.segmented)
            .labelsHidden()
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 8)
    }

    private func slider(_ title: LocalizedStringKey, value: Double, range: ClosedRange<Double>, step: Double, set: @escaping @Sendable (Double) -> Void) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text(title).mono(.titleSmall).foregroundStyle(Mono.text)
                Spacer()
                Text(value.formatted(.number.precision(.fractionLength(2)))).mono(.labelMedium).foregroundStyle(Mono.muted).monospacedDigit()
            }
            Slider(value: Binding(get: { value }, set: set), in: range, step: step)
                .tint(Mono.text)
                .accessibilityLabel(Text(title))
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 6)
    }

    private func toggle(_ title: LocalizedStringKey, _ subtitle: LocalizedStringKey, isOn: Bool, set: @escaping @Sendable (Bool) -> Void) -> some View {
        Toggle(isOn: Binding(get: { isOn }, set: set)) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).mono(.titleSmall).foregroundStyle(Mono.text)
                Text(subtitle).mono(.bodySmall).foregroundStyle(Mono.muted)
            }
        }
        .toggleStyle(LabeledMonoToggle())
        .padding(.horizontal, 20)
        .padding(.vertical, 6)
    }
}

private struct EditorTextField: View {
    let title: LocalizedStringKey
    let value: String
    var placeholder: LocalizedStringKey = ""
    var commitOnSubmit = false
    let commit: (String) -> Void
    @State private var text = ""
    @FocusState private var focused: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title).mono(.titleSmall).foregroundStyle(Mono.text)
            TextField(placeholder, text: $text)
                .focused($focused)
                .submitLabel(.done)
                .autocorrectionDisabled()
                .font(.system(size: 15))
                .foregroundStyle(Mono.text)
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(Mono.elevated, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                .onSubmit { commit(text); text = value }
                .onChange(of: text) { if !commitOnSubmit, focused { commit(text) } }
                .onChange(of: focused) { _, f in
                    if !f {
                        if commitOnSubmit, text != value { commit(text) }
                        text = value
                    }
                }
                .onChange(of: value) { if !focused { text = value } }
                .onAppear { text = value }
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 6)
    }
}

private enum ThemeColorKey: String, CaseIterable, Identifiable {
    case background, surface, surface2, surface3, border, text, muted, accent, onAccent, danger

    var id: String { rawValue }

    var title: LocalizedStringKey {
        switch self {
        case .background: "Background"
        case .surface: "Surface"
        case .surface2: "Raised surface"
        case .surface3: "Elevated surface"
        case .border: "Border"
        case .text: "Text"
        case .muted: "Muted text"
        case .accent: "Accent"
        case .onAccent: "Text on accent"
        case .danger: "Danger"
        }
    }

    func get(_ c: ThemeColors) -> String {
        switch self {
        case .background: c.background
        case .surface: c.surface
        case .surface2: c.surface2
        case .surface3: c.surface3
        case .border: c.border
        case .text: c.text
        case .muted: c.muted
        case .accent: c.accent
        case .onAccent: c.onAccent
        case .danger: c.danger
        }
    }

    func set(_ c: inout ThemeColors, _ v: String) {
        switch self {
        case .background: c.background = v
        case .surface: c.surface = v
        case .surface2: c.surface2 = v
        case .surface3: c.surface3 = v
        case .border: c.border = v
        case .text: c.text = v
        case .muted: c.muted = v
        case .accent: c.accent = v
        case .onAccent: c.onAccent = v
        case .danger: c.danger = v
        }
    }
}

private struct ThemeColorRow: View {
    let key: ThemeColorKey
    let value: String
    let commit: (String) -> Void
    @State private var text = ""
    @FocusState private var focused: Bool

    var body: some View {
        HStack(spacing: 12) {
            ColorPicker(selection: Binding(get: { Color(hexString: value) }, set: { commit($0.hexString) }), supportsOpacity: false) {
                Text(key.title).mono(.titleSmall).foregroundStyle(Mono.text)
            }
            TextField("#000000", text: $text)
                .focused($focused)
                .submitLabel(.done)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .font(.system(size: 14, design: .monospaced))
                .foregroundStyle(Mono.text)
                .multilineTextAlignment(.center)
                .frame(width: 92)
                .padding(.vertical, 7)
                .background(Mono.elevated, in: RoundedRectangle(cornerRadius: 8, style: .continuous))
                .onSubmit(apply)
                .onChange(of: focused) { _, f in if !f { apply() } }
                .onChange(of: value) { if !focused { text = value } }
                .onAppear { text = value }
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 4)
    }

    private func apply() {
        let raw = text.trimmingCharacters(in: .whitespaces).lowercased()
        let hex = raw.hasPrefix("#") ? raw : "#" + raw
        let body = hex.dropFirst()
        if (body.count == 6 || body.count == 3), body.allSatisfy(\.isHexDigit), hex != value {
            commit(hex)
        }
        text = value
    }
}

private struct ThemeLinkAlert: ViewModifier {
    let model: AppModel

    func body(content: Content) -> some View {
        let store = CustomThemeStore.shared
        let pending = store.pending
        content.alert(
            pending.map { String(localized: "Apply theme “\($0.name)”?") } ?? "",
            isPresented: Binding(get: { store.pending != nil }, set: { if !$0 { store.pending = nil } }),
            presenting: pending
        ) { spec in
            Button("Apply") {
                store.install(spec)
                store.pending = nil
                let art = model.player.currentTrack?.artwork
                Task { await model.updateAccent(for: art) }
            }
            Button("Cancel", role: .cancel) { store.pending = nil }
        } message: { spec in
            Text(spec.author.isEmpty ? String(localized: "It will be saved to My themes.") : String(localized: "By \(spec.author). It will be saved to My themes."))
        }
    }
}

extension View {
    func themeLinks(_ model: AppModel) -> some View {
        modifier(ThemeLinkAlert(model: model))
    }
}
