import MonochromeCore
import SwiftUI

struct DevicesButton: View {
    @Environment(DeviceConnect.self) private var devices
    @State private var showing = false

    var body: some View {
        ToggleIcon(icon: devices.remote != nil ? "hifispeaker.fill" : "hifispeaker", active: devices.remote != nil) { showing = true }
            .sheet(isPresented: $showing) { DevicesSheet() }
    }
}

struct DevicesSheet: View {
    @Environment(DeviceConnect.self) private var devices
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("Devices").mono(.titleLarge).foregroundStyle(Mono.text)
                .padding(.horizontal, 20).padding(.top, 24).padding(.bottom, 8)
            if !devices.enabled {
                note("Turn on Sync Across Devices in Settings to control playback on your other devices.")
            } else if !devices.status.connected {
                note("Sign in to see your other devices. Connecting…")
            } else {
                ForEach(devices.status.devices, id: \.id) { d in
                    row(d)
                }
                if devices.status.devices.count < 2 {
                    note("Open Monochrome on another device signed in to the same account.")
                }
            }
            Color.clear.frame(height: 16)
        }
        .sizedSheet()
    }

    private func row(_ d: ConnectDevice) -> some View {
        Button {
            devices.transfer(to: d.id)
            dismiss()
        } label: {
            HStack(spacing: 16) {
                Image(systemName: Self.icon(d.kind))
                    .font(.system(size: 20))
                    .foregroundStyle(d.active ? Mono.text : Mono.muted)
                    .frame(width: 28)
                VStack(alignment: .leading, spacing: 2) {
                    Text(d.isSelf ? String(localized: "\(d.name) (this device)") : d.name)
                        .mono(d.active ? .titleMedium : .bodyLarge).foregroundStyle(Mono.text).lineLimit(1)
                    if d.active { Text("Playing").mono(.bodySmall).foregroundStyle(Mono.muted) }
                }
                Spacer()
                if d.active { Image(systemName: "speaker.wave.2.fill").foregroundStyle(Mono.text) }
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 12)
            .background(d.active ? Mono.text.opacity(0.06) : .clear)
            .contentShape(Rectangle())
        }
        .buttonStyle(RowPressStyle())
        .disabled(d.active)
    }

    private func note(_ text: LocalizedStringKey) -> some View {
        Text(text).mono(.bodyMedium).foregroundStyle(Mono.muted)
            .padding(.horizontal, 20).padding(.vertical, 12)
    }

    static func icon(_ kind: String) -> String {
        switch kind {
        case "phone": "iphone"
        case "tablet": "ipad"
        case "tv": "tv"
        case "speaker": "hifispeaker"
        case "web", "browser": "globe"
        default: "laptopcomputer"
        }
    }
}

struct RemoteCard: View {
    let remote: ConnectPlayback
    @Environment(DeviceConnect.self) private var devices

    var body: some View {
        VStack(spacing: 10) {
            TimelineView(.periodic(from: .now, by: 0.5)) { ctx in
                let pos = devices.remotePosition(remote, at: ctx.date)
                let f = remote.duration > 0 ? min(max(pos / remote.duration, 0), 1) : 0
                VStack(spacing: 4) {
                    GeometryReader { g in
                        ZStack(alignment: .leading) {
                            Capsule().fill(.white.opacity(0.18))
                            Capsule().fill(.white).frame(width: max(4, g.size.width * f))
                        }
                    }
                    .frame(height: 4)
                    HStack {
                        Text(formatDuration(Int64(pos * 1000))).monospacedDigit()
                        Spacer()
                        Text("-" + formatDuration(Int64(max(0, remote.duration - pos) * 1000))).monospacedDigit()
                    }
                    .mono(.labelMedium).foregroundStyle(Mono.muted)
                }
                .environment(\.layoutDirection, .leftToRight)
            }
            HStack(spacing: 10) {
                Image(systemName: "hifispeaker.fill").foregroundStyle(.white)
                VStack(alignment: .leading, spacing: 1) {
                    Text("Playing on \(devices.status.activeName ?? String(localized: "another device"))").mono(.labelLarge).foregroundStyle(.white).lineLimit(1)
                    if let t = remote.track {
                        Text(verbatim: "\(t.title) · \(Track(t).artistLine)").mono(.bodySmall).foregroundStyle(.white.opacity(0.7)).lineLimit(1)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                Button("Play here") { devices.playHere() }
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(.black)
                    .padding(.horizontal, 14).padding(.vertical, 8)
                    .background(.white, in: Capsule())
                    .buttonStyle(PressStyle(scale: 0.92))
            }
        }
        .padding(.horizontal, 28)
        .padding(.vertical, 4)
    }
}
