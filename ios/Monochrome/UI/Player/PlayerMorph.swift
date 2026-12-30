import SwiftUI

/// One position shared by the mini and full player: 0 is the pill, 1 is full screen.
@MainActor
@Observable
final class PlayerMorph {
    private(set) var at: CGFloat = 0
    private(set) var open = false
    /// The full player stays on screen until it has shrunk back into the pill.
    private(set) var mounted = false

    /// The pill and its cover, in screen coordinates.
    var pill: CGRect = .zero
    var pillArt: CGRect = .zero
    var pillRadius: CGFloat = 0
    var pillArtRadius: CGFloat = 6
    var pillInline = false
    var height: CGFloat = 0

    /// What is on screen right now, including halfway through an animation.
    @ObservationIgnored let live = Live()
    @ObservationIgnored private var held: CGFloat = 0
    @ObservationIgnored private var appeared = false
    @ObservationIgnored private var run = 0

    final class Live: @unchecked Sendable { var at: CGFloat = 0 }

    private var travel: CGFloat { max(pill.minY, 150) }
    var pulled: CGFloat { (1 - held) * travel }
    var lifted: CGFloat { held * travel }

    func sync(_ open: Bool) {
        guard open != self.open else { return }
        self.open = open
        if open, !appeared {
            mounted = true
        } else {
            settle(open)
        }
    }

    func onAppear() {
        appeared = true
        if open { settle(true) }
    }

    func onDisappear() {
        appeared = false
        mounted = false
        jump(0)
    }

    func grab() {
        run += 1
        held = min(max(live.at, 0), 1)
        mounted = true
        jump(held)
    }

    func drag(_ dy: CGFloat, from start: CGFloat) {
        held = min(max(start - dy / travel, 0), 1)
        jump(held)
    }

    var grabbed: CGFloat { held }

    func settle(_ open: Bool, velocity: CGFloat = 0) {
        self.open = open
        run += 1
        let mine = run
        let goal: CGFloat = open ? 1 : 0
        let left = goal - live.at
        let push = abs(left) > 0.02 ? min(max(-velocity / travel / left, -20), 20) : 0
        withAnimation(.interpolatingSpring(mass: 1, stiffness: 260, damping: 32.2, initialVelocity: push), completionCriteria: .logicallyComplete) {
            at = goal
        } completion: {
            if self.run == mine, !self.open { self.mounted = false }
        }
    }

    private func jump(_ v: CGFloat) {
        var t = Transaction()
        t.disablesAnimations = true
        withTransaction(t) { at = v }
        live.at = v
    }

    fileprivate func top(_ p: CGFloat) -> CGFloat {
        mix(pill.isEmpty ? height : pill.minY, 0, min(max(p, 0), 1))
    }
}

func ramp(_ v: CGFloat, _ from: CGFloat, _ to: CGFloat) -> CGFloat { min(max((v - from) / (to - from), 0), 1) }

private func mix(_ a: CGFloat, _ b: CGFloat, _ p: CGFloat) -> CGFloat { a + (b - a) * p }

private struct WindowShape: Shape {
    var p: CGFloat
    let pill: CGRect
    let radius: CGFloat

    func path(in rect: CGRect) -> Path {
        guard p < 1 else { return Path(rect) }
        let from = pill.isEmpty ? CGRect(x: 0, y: rect.height, width: rect.width, height: 0) : pill
        let wide = 1 - (1 - p) * (1 - p)
        let left = mix(from.minX, 0, wide), right = mix(from.maxX, rect.width, wide)
        let top = mix(from.minY, 0, p), bottom = mix(from.maxY, rect.height, p)
        let box = CGRect(x: left, y: top, width: max(right - left, 0), height: max(bottom - top, 0))
        let r = min(mix(radius, 40, ramp(p, 0, 0.3)), box.height / 2) * (1 - ramp(p, 0.97, 1) * 0.2)
        return Path(roundedRect: box, cornerRadius: r, style: .continuous)
    }
}

/// Clips the full player to a window that grows out of the pill. Touches outside it go to the page behind.
private struct MorphWindow: ViewModifier, @MainActor Animatable {
    var p: CGFloat
    let morph: PlayerMorph

    var animatableData: CGFloat {
        get { p }
        set { p = newValue; morph.live.at = newValue }
    }

    func body(content: Content) -> some View {
        let p = min(max(p, 0), 1)
        let shape = WindowShape(p: p, pill: morph.pill, radius: morph.pillRadius)
        content
            .offset(y: morph.top(p))
            .clipShape(shape)
            .contentShape(shape)
            .opacity(ramp(p, 0, 0.05))
            .background { Color.black.opacity(0.5 * p).allowsHitTesting(false) }
    }
}

private struct MorphFade: ViewModifier, @MainActor Animatable {
    var p: CGFloat
    let from: CGFloat
    let to: CGFloat

    var animatableData: CGFloat {
        get { p }
        set { p = newValue }
    }

    func body(content: Content) -> some View {
        content.opacity(ramp(p, from, to))
    }
}

/// Moves the full player's cover between its own place and the pill's.
private struct MorphArt: ViewModifier, @MainActor Animatable {
    var p: CGFloat
    let morph: PlayerMorph
    let frame: CGRect

    var animatableData: CGFloat {
        get { p }
        set { p = newValue }
    }

    func body(content: Content) -> some View {
        let p = min(max(p, 0), 1)
        let from = morph.pillArt.offsetBy(dx: 0, dy: -morph.pill.minY)
        let ready = p < 1 && frame.width > 0 && !morph.pillArt.isEmpty
        let scale = ready ? mix(from.width, frame.width, p) / frame.width : 1
        content
            .scaleEffect(scale, anchor: .topLeading)
            .offset(x: ready ? mix(from.minX, frame.minX, p) - frame.minX : 0, y: ready ? mix(from.minY, frame.minY, p) - frame.minY : 0)
    }
}

/// A corner that looks like the pill's on the pill, whatever the cover is scaled to.
private struct MorphCorner: ViewModifier, @MainActor Animatable {
    var p: CGFloat
    let morph: PlayerMorph
    let width: CGFloat
    let radius: CGFloat

    var animatableData: CGFloat {
        get { p }
        set { p = newValue }
    }

    func body(content: Content) -> some View {
        let p = min(max(p, 0), 1)
        let scale = width > 0 && !morph.pillArt.isEmpty ? mix(morph.pillArt.width, width, p) / width : 1
        content.clipShape(ThemeLook.coverShape(circle: false, radius: mix(morph.pillArtRadius / max(scale, 0.01), radius, p)))
    }
}

/// The pill's contents, fading out inside the growing window.
struct PillCopy: View {
    @Environment(Router.self) private var router

    var body: some View {
        let morph = router.morph
        Group {
            if #available(iOS 26.1, *), ThemeLook.glass { AccessoryPlayer(copy: true) } else { MiniPlayer(copy: true) }
        }
        .frame(width: morph.pill.width, height: morph.pill.height)
        .morphFade(morph, 0.15, 0.03)
        .offset(x: morph.pill.minX)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// Reports where the pill is, so the full player can grow out of it.
private struct MorphPill: ViewModifier {
    let morph: PlayerMorph
    let radius: CGFloat?
    let copy: Bool

    func body(content: Content) -> some View {
        content.onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: {
            guard !copy else { return }
            morph.pill = $0
            morph.pillRadius = radius ?? $0.height / 2
        }
    }
}

extension View {
    func morphWindow(_ m: PlayerMorph) -> some View { modifier(MorphWindow(p: m.at, morph: m)) }
    func morphFade(_ m: PlayerMorph, _ from: CGFloat, _ to: CGFloat) -> some View { modifier(MorphFade(p: m.at, from: from, to: to)) }
    func morphArt(_ m: PlayerMorph, frame: CGRect) -> some View { modifier(MorphArt(p: m.at, morph: m, frame: frame)) }
    func morphCorner(_ m: PlayerMorph, width: CGFloat, radius: CGFloat) -> some View { modifier(MorphCorner(p: m.at, morph: m, width: width, radius: radius)) }
    func morphPill(_ m: PlayerMorph, radius: CGFloat?, copy: Bool) -> some View { modifier(MorphPill(morph: m, radius: radius, copy: copy)) }
    func morphPillArt(_ m: PlayerMorph, radius: CGFloat, copy: Bool) -> some View {
        opacity(copy ? 0 : 1).onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: {
            guard !copy else { return }
            m.pillArt = $0
            m.pillArtRadius = radius
        }
    }

    /// Drag up to open, sideways to change song.
    func pillGesture(_ m: PlayerMorph, sideways: Binding<CGFloat>, reach: CGFloat, player: PlayerEngine, open: @escaping (Bool) -> Void) -> some View {
        modifier(PillGesture(morph: m, sideways: sideways, reach: reach, player: player, open: open))
    }
}

private struct PillGesture: ViewModifier {
    let morph: PlayerMorph
    @Binding var sideways: CGFloat
    let reach: CGFloat
    let player: PlayerEngine
    let open: (Bool) -> Void
    @State private var axis: Axis?
    @State private var start: CGFloat = 0
    @GestureState private var down = false

    func body(content: Content) -> some View {
        content
            .gesture(
                DragGesture(minimumDistance: 10, coordinateSpace: .global)
                    .updating($down) { _, s, _ in s = true }
                    .onChanged { v in
                        if axis == nil {
                            axis = abs(v.translation.width) > abs(v.translation.height) ? .horizontal : .vertical
                            if axis == .vertical {
                                morph.grab()
                                start = morph.grabbed
                            }
                        }
                        if axis == .vertical { morph.drag(v.translation.height, from: start) } else { sideways = v.translation.width }
                    }
                    .onEnded { v in
                        let was = axis
                        axis = nil
                        if was == .vertical {
                            let go = v.velocity.height < 600 && (morph.lifted > 120 || v.velocity.height < -600)
                            morph.settle(go, velocity: v.velocity.height)
                            open(go)
                        } else {
                            if v.translation.width < -reach { player.next() } else if v.translation.width > reach { player.previous() }
                            withAnimation(.spring(ratio: 0.8, stiffness: 500)) { sideways = 0 }
                        }
                    }
            )
            .onChange(of: down) { _, on in
                guard !on else { return }
                // The system took the touch away, so no end arrives.
                Task { @MainActor in
                    guard let was = axis else { return }
                    axis = nil
                    if was == .vertical { morph.settle(false); open(false) } else { withAnimation(.spring(ratio: 0.8, stiffness: 500)) { sideways = 0 } }
                }
            }
    }
}
