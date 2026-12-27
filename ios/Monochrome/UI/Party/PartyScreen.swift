import MonochromeCore
import SwiftUI

private let nameLimit = 100
private let nickLimit = 40
private let chatLimit = 500

struct PartyScreen: View {
    @Environment(PartyStore.self) private var party

    var body: some View {
        Group {
            if let state = party.state { PartyRoom(state: state) } else { PartyLanding() }
        }
        .background(Mono.black)
        .hideNavBar()
    }
}

private struct PartyBar<Actions: View>: View {
    let title: String
    @ViewBuilder let actions: Actions
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        HStack(spacing: 4) {
            IconButton(icon: "chevron.backward", size: 18, frame: 44, glass: true) { dismiss() }
            Text(title).mono(.titleLarge).foregroundStyle(Mono.text).lineLimit(1)
            Spacer(minLength: 0)
            actions
        }
        .padding(4)
    }
}

private struct MainButton: View {
    let title: String
    var busy = false
    var enabled = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            ZStack {
                if busy { ProgressView().tint(Mono.muted) } else { Text(title).mono(.labelLarge) }
            }
            .foregroundStyle(enabled && !busy ? Mono.onText : Mono.muted)
            .frame(maxWidth: .infinity)
            .frame(height: 48)
            .background(enabled && !busy ? Mono.text : Mono.elevated, in: Capsule())
        }
        .buttonStyle(PressStyle(scale: 0.98))
        .disabled(!enabled || busy)
    }
}

private struct Hint: View {
    let text: String
    init(_ text: String) { self.text = text }

    var body: some View {
        Text(text).mono(.bodyMedium).foregroundStyle(Mono.muted).frame(maxWidth: .infinity, alignment: .leading).fixedSize(horizontal: false, vertical: true)
    }
}

private struct Panel<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 14) { content }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Mono.raised, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
    }
}

private struct PartyLanding: View {
    @Environment(PartyStore.self) private var party
    @Environment(AccountStore.self) private var account
    @Environment(Router.self) private var router
    @State private var available = true
    @State private var attempt = 0
    @State private var name: String?
    @State private var code = ""
    @State private var wrong = false
    @State private var busy = false
    @State private var back: String?

    private var fallback: String {
        _ = account.user
        return party.ownerName.map { String(localized: "\($0)'s Party") } ?? String(localized: "Listening Party")
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                PartyBar(title: String(localized: "Listening Parties")) {}.padding(.horizontal, -20)
                Hint(String(localized: "Listen to music together with your friends in real time. Host controls the music, everyone enjoys it."))
                if available { forms } else {
                    MessageState(
                        icon: "wifi.exclamationmark",
                        title: String(localized: "Temporarily unavailable"),
                        message: String(localized: "Listening parties could not connect to the realtime server. Try again in a moment."),
                        action: String(localized: "Retry"),
                        onAction: { attempt += 1 }
                    )
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 24)
        }
        .scrollIndicators(.hidden)
        .scrollDismissesKeyboard(.interactively)
        .task(id: attempt) {
            back = party.returnable
            available = await party.available()
        }
    }

    @ViewBuilder private var forms: some View {
        if let back {
            Panel {
                Text("You are already in a listening party.").mono(.bodyLarge).foregroundStyle(Mono.text)
                MainButton(title: String(localized: "Return to Party"), busy: party.joining) { party.open(back) }
            }
        }
        Panel {
            EditorField(label: String(localized: "Party name"), text: Binding(get: { name ?? fallback }, set: { name = String($0.prefix(nameLimit)) }))
            MainButton(title: String(localized: "Create Listening Party"), busy: busy, action: create)
            if account.user == nil {
                Hint(String(localized: "Hosting as a guest works. Sign in to use your profile name and avatar in chat."))
                PillButton(title: String(localized: "Sign In")) { router.open(.login) }
            }
        }
        Panel {
            Text("Join with a code").mono(.titleMedium).foregroundStyle(Mono.text)
            EditorField(
                label: String(localized: "Party code or link"),
                text: Binding(get: { code }, set: { code = $0; wrong = false }),
                keyboard: .URL,
                error: wrong,
                hint: wrong ? String(localized: "That isn't a party code or link") : nil
            )
            .submitLabel(.join)
            .onSubmit(open)
            MainButton(title: String(localized: "Join Party"), busy: party.joining, enabled: !code.trimmingCharacters(in: .whitespaces).isEmpty, action: open)
        }
    }

    private func open() {
        let typed = code.trimmingCharacters(in: .whitespaces)
        guard !typed.isEmpty, !party.joining else { return }
        let id = partyCode(input: typed)
        wrong = id == nil
        if let id { party.open(id) }
    }

    private func create() {
        guard !busy else { return }
        busy = true
        let typed = (name ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let title = typed.isEmpty ? fallback : typed
        Task {
            do { try await party.create(title) } catch { router.showToast(String(localized: "Could not create party")) }
            busy = false
        }
    }
}

struct JoinPartySheet: View {
    let id: String
    @Environment(PartyStore.self) private var party
    @Environment(Router.self) private var router
    @Environment(\.dismiss) private var dismiss
    @State private var guest = false
    @State private var nickname = ""
    @State private var busy = false

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text("Join Party").mono(.titleLarge).foregroundStyle(Mono.text)
            if guest {
                Hint(String(localized: "Enter a nickname to join the party!"))
                EditorField(label: String(localized: "Your nickname"), text: Binding(get: { nickname }, set: { nickname = String($0.prefix(nickLimit)) }))
                    .submitLabel(.join)
                    .onSubmit { if !nickname.trimmingCharacters(in: .whitespaces).isEmpty { join() } }
                MainButton(title: String(localized: "Join as Guest"), busy: busy, enabled: !nickname.trimmingCharacters(in: .whitespaces).isEmpty, action: join)
                PillButton(title: String(localized: "Sign In")) {
                    dismiss()
                    router.open(.login)
                }
            } else {
                Hint(String(localized: "You are about to join a listening party. Everyone in the party will see your profile. Are you ready to listen together?"))
                MainButton(title: String(localized: "Join Party"), busy: busy, action: join)
            }
        }
        .padding(20)
        .padding(.top, 12)
        .menuSheet()
        .onAppear {
            if case .nickname(let suggested) = party.prompt(id) {
                guest = true
                if nickname.isEmpty { nickname = suggested }
            }
        }
    }

    private func join() {
        guard !busy else { return }
        busy = true
        Task {
            do {
                try await party.join(id, nickname: guest ? nickname.trimmingCharacters(in: .whitespaces) : nil)
            } catch { party.failedToJoin() }
            busy = false
            dismiss()
        }
    }
}

private enum PartySection: CaseIterable {
    case chat, requests, listeners

    var title: String {
        switch self {
        case .chat: String(localized: "Chat")
        case .requests: String(localized: "Requests")
        case .listeners: String(localized: "Listeners")
        }
    }
}

private struct PartyRoom: View {
    let state: PartyState
    @Environment(PartyStore.self) private var party
    @Environment(Router.self) private var router
    @State private var section = PartySection.chat
    @State private var ending = false
    @FocusState private var typing: Bool

    var body: some View {
        VStack(spacing: 0) {
            PartyBar(title: state.name) {
                if let url = URL(string: state.link) {
                    ShareLink(item: url) {
                        Image(systemName: "square.and.arrow.up").font(.system(size: 19, weight: .medium)).foregroundStyle(Mono.text).frame(width: 44, height: 44)
                    }
                    .buttonStyle(PressStyle(scale: 0.88))
                    .accessibilityLabel("Send link")
                }
                IconButton(icon: "rectangle.portrait.and.arrow.right", size: 19) {
                    if state.isHost { ending = true } else { party.leave() }
                }
                .accessibilityLabel("Leave")
            }
            if !typing { PartyHeader(state: state).padding(.horizontal, 16) }
            HStack(spacing: 8) {
                ForEach(PartySection.allCases, id: \.self) { s in
                    let on = s == section
                    let n = count(s)
                    Button { section = s } label: {
                        Text(n > 0 ? "\(s.title) \(n.formatted())" : s.title)
                            .mono(.labelLarge)
                            .lineLimit(1)
                            .foregroundStyle(on ? Mono.onText : Mono.text)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 9)
                            .background(on ? Mono.text : Mono.elevated, in: Capsule())
                    }
                    .buttonStyle(PressStyle())
                    .accessibilityAddTraits(on ? .isSelected : [])
                }
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            switch section {
            case .chat: PartyChat(state: state, focused: $typing)
            case .requests: requests
            case .listeners:
                ScrollView {
                    LazyVStack(spacing: 0) {
                        ForEach(state.members, id: \.id) { MemberRow(member: $0) }
                    }
                }
            }
        }
        .onChange(of: typing) { _, on in withAnimation(.easeOut(duration: 0.2)) { router.typing = on } }
        .onDisappear { router.typing = false }
        .alert("End Party?", isPresented: $ending) {
            Button("Cancel", role: .cancel) {}
            Button("End Party", role: .destructive) { party.leave() }
        } message: {
            Text("Leaving will end the party for everyone. Are you sure?")
        }
    }

    private func count(_ s: PartySection) -> Int {
        switch s {
        case .chat: 0
        case .requests: state.requests.count
        case .listeners: state.members.count
        }
    }

    @ViewBuilder private var requests: some View {
        if state.requests.isEmpty {
            Hint(String(localized: "No requests yet. Open a song's menu and choose “\(String(localized: "Request in party"))”."))
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
            Spacer(minLength: 0)
        } else {
            ScrollView {
                LazyVStack(spacing: 0) {
                    ForEach(state.requests, id: \.id) { r in
                        let track = Track(r.track)
                        HStack(spacing: 12) {
                            Artwork(url: track.cover, radius: 4, pixels: 160).frame(width: 46, height: 46)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(track.title).mono(.bodyLarge).foregroundStyle(Mono.text).lineLimit(1)
                                Text("\(track.artistLine) · \(r.requestedBy)" as String).mono(.bodyMedium).foregroundStyle(Mono.muted).lineLimit(1)
                            }
                            Spacer(minLength: 0)
                            if state.isHost { PillButton(title: String(localized: "Queue")) { party.accept(r) } }
                        }
                        .padding(.horizontal, 16)
                        .frame(height: 64)
                    }
                }
            }
        }
    }
}

private struct PartyHeader: View {
    let state: PartyState
    @Environment(Router.self) private var router

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Hint([
                String(localized: "Hosted by \(state.hostName ?? String(localized: "Unknown"))"),
                String(localized: "\(state.members.count) listening"),
            ].joined(separator: " · "))
            HStack(spacing: 14) {
                let track = state.track.map(Track.init)
                if let track {
                    Artwork(url: track.cover, radius: 6, pixels: 200).frame(width: 56, height: 56)
                } else {
                    RoundedRectangle(cornerRadius: 6, style: .continuous).fill(Mono.elevated).frame(width: 56, height: 56)
                        .overlay(Image(systemName: "music.note").font(.system(size: 20)).foregroundStyle(Mono.muted))
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(track?.title ?? String(localized: "Nothing playing")).mono(.titleMedium).foregroundStyle(Mono.text).lineLimit(1)
                    if let track { Text(track.artistLine).mono(.bodyMedium).foregroundStyle(Mono.muted).lineLimit(1) }
                    Text(status).mono(.bodySmall).foregroundStyle(Mono.muted).lineLimit(2)
                }
                Spacer(minLength: 0)
                if state.track != nil, state.connected, state.playing, !state.held { EqualizerBars(playing: true, color: Mono.text) }
            }
            .padding(12)
            .background(Mono.raised, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            Button {
                UIPasteboard.general.string = state.link
                router.showToast(String(localized: "Link copied to clipboard!"))
            } label: {
                HStack(spacing: 10) {
                    Text("Party code: \(state.id)").mono(.bodyMedium).foregroundStyle(Mono.text).lineLimit(1)
                    Image(systemName: "doc.on.doc").font(.system(size: 13, weight: .medium)).foregroundStyle(Mono.muted)
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 9)
                .background(Mono.raised, in: Capsule())
            }
            .buttonStyle(PressStyle(scale: 0.98))
        }
    }

    private var status: String {
        if !state.connected { return String(localized: "Reconnecting…") }
        if state.track == nil {
            return state.isHost ? String(localized: "Play something to start the party") : String(localized: "Waiting for the host to play something")
        }
        if state.held { return String(localized: "You paused. Press play to catch up with the party.") }
        return state.playing ? String(localized: "Now playing") : String(localized: "Paused")
    }
}

private struct PartyAvatar: View {
    let url: String?
    let name: String
    let size: CGFloat

    var body: some View {
        if let url {
            Artwork(url: url, circle: true, pixels: 132).frame(width: size, height: size)
        } else {
            Text(name.trimmingCharacters(in: .whitespaces).prefix(1).uppercased())
                .font(ThemeLook.fixed(size: size * 0.46, weight: .semibold))
                .foregroundStyle(Mono.text)
                .frame(width: size, height: size)
                .background(Mono.elevated, in: Circle())
        }
    }
}

private struct MemberRow: View {
    let member: PartyMember

    var body: some View {
        HStack(spacing: 12) {
            PartyAvatar(url: member.avatarUrl, name: member.name, size: 38).accessibilityHidden(true)
            Text(member.name).mono(.bodyLarge).foregroundStyle(Mono.text).lineLimit(1)
            Spacer(minLength: 0)
            Text(tags).mono(.bodyMedium).foregroundStyle(Mono.muted)
        }
        .padding(.horizontal, 16)
        .frame(height: 56)
        .accessibilityElement(children: .combine)
    }

    private var tags: String {
        [
            member.isSelf ? String(localized: "You") : nil,
            member.isHost ? String(localized: "Host") : nil,
        ].compactMap { $0 }.joined(separator: " · ")
    }
}

private struct PartyChat: View {
    let state: PartyState
    var focused: FocusState<Bool>.Binding
    @Environment(PartyStore.self) private var party
    @Environment(Router.self) private var router
    @State private var text = ""

    private var empty: Bool { text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    var body: some View {
        VStack(spacing: 0) {
            if state.messages.isEmpty {
                Text("No messages yet. Say hi!").mono(.bodyMedium).foregroundStyle(Mono.muted).frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ScrollViewReader { proxy in
                    ScrollView {
                        LazyVStack(spacing: 0) {
                            ForEach(state.messages, id: \.id) { MessageRow(message: $0) }
                        }
                    }
                    .defaultScrollAnchor(.bottom)
                    .scrollDismissesKeyboard(.interactively)
                    .onChange(of: state.messages.last?.id) { _, id in
                        if let id { withAnimation(.easeOut(duration: 0.2)) { proxy.scrollTo(id, anchor: .bottom) } }
                    }
                }
            }
            if let typists {
                Text(typists).mono(.bodySmall).foregroundStyle(Mono.muted).lineLimit(1)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 20)
                    .padding(.vertical, 4)
            }
            HStack(alignment: .bottom, spacing: 4) {
                TextField("", text: $text, prompt: Text("Message").foregroundStyle(Mono.faint), axis: .vertical)
                    .accessibilityLabel("Message")
                    .font(ThemeLook.fixed(size: 16))
                    .foregroundStyle(Mono.text)
                    .tint(Mono.text)
                    .lineLimit(1...4)
                    .focused(focused)
                    .submitLabel(.send)
                    .padding(.vertical, 13)
                IconButton(icon: "arrow.up.circle.fill", size: 26, color: empty ? Mono.faint : Mono.text, frame: 46, action: send)
                    .disabled(empty)
                    .accessibilityLabel("Send")
            }
            .padding(.leading, 18)
            .padding(.trailing, 2)
            .background(Mono.elevated, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
        }
        .onChange(of: text) { old, new in typed(old, new) }
        .onDisappear { party.typing(false) }
    }

    private var typists: String? {
        let names = state.typing
        switch names.count {
        case 0: return nil
        case 1: return String(localized: "\(names[0]) is typing…")
        case 2: return String(localized: "\(names[0]) and \(names[1]) are typing…")
        default: return String(localized: "\(names[0]) and \(names.count - 1) others are typing…")
        }
    }

    private func typed(_ old: String, _ new: String) {
        if new == old + "\n" {
            text = old
            return send(old)
        }
        if new.count > chatLimit { text = String(new.prefix(chatLimit)) }
        party.typing(!new.isEmpty)
    }

    private func send() { send(text) }

    private func send(_ message: String) {
        guard !message.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        if party.chat(message) { text = "" } else { router.showToast(String(localized: "Reconnecting…")) }
    }
}

private struct MessageRow: View {
    let message: PartyMessage
    @State private var shown: Set<URL> = []

    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            if message.continued {
                Color.clear.frame(width: 34, height: 1)
            } else {
                PartyAvatar(url: message.avatarUrl, name: message.sender, size: 34).accessibilityHidden(true)
            }
            VStack(alignment: .leading, spacing: 2) {
                if !message.continued {
                    Text(message.mine ? String(localized: "You") : message.sender).mono(.labelLarge).foregroundStyle(Mono.muted).lineLimit(1)
                }
                if !content.characters.isEmpty {
                    Text(content).mono(.bodyLarge).foregroundStyle(Mono.text).tint(Mono.text).fixedSize(horizontal: false, vertical: true)
                }
                ForEach(images, id: \.self) { url in
                    if message.mine || shown.contains(url) {
                        AsyncImage(url: url) { $0.resizable().scaledToFit() } placeholder: { Mono.raised.frame(width: 120, height: 80) }
                            .frame(maxWidth: 260, maxHeight: 220, alignment: .leading)
                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                            .padding(.top, 4)
                    } else {
                        Button { shown.insert(url) } label: {
                            Text("Show image").mono(.labelLarge).foregroundStyle(Mono.text)
                                .padding(.horizontal, 14).padding(.vertical, 12)
                                .background(Mono.raised, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                        }
                        .buttonStyle(.plain)
                        .padding(.top, 4)
                    }
                }
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 16)
        .padding(.top, message.continued ? 2 : 10)
    }

    private var content: AttributedString {
        message.parts.reduce(into: AttributedString()) { out, part in
            switch part {
            case .text(let text): out += AttributedString(text)
            case .link(let url):
                var link = AttributedString(url)
                link.link = URL(string: url)
                link.underlineStyle = .single
                out += link
            case .image: break
            }
        }
    }

    private var images: [URL] {
        message.parts.compactMap { if case .image(let url) = $0 { URL(string: url) } else { nil } }
    }
}
