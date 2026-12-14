import SwiftUI

/// Liquid Glass on iOS 26+, a material card before that.
struct GlassCard: ViewModifier {
    var radius: CGFloat
    func body(content: Content) -> some View {
        let shape = RoundedRectangle(cornerRadius: radius, style: .continuous)
        if #available(iOS 26.0, *) {
            content.glassEffect(.regular, in: shape)
        } else {
            content
                .background(.ultraThinMaterial, in: shape)
                .overlay(shape.strokeBorder(Color.white.opacity(0.45), lineWidth: 1))
                .shadow(color: .black.opacity(0.08), radius: 16, y: 8)
        }
    }
}

extension View {
    func glassCard(_ radius: CGFloat = 28) -> some View { modifier(GlassCard(radius: radius)) }
    /// A capsule or circle of glass for small controls.
    @ViewBuilder func glassPill<S: Shape>(_ shape: S) -> some View {
        if #available(iOS 26.0, *) { self.glassEffect(.regular.interactive(), in: shape) }
        else { self.background(.ultraThinMaterial, in: shape) }
    }
}

/// Background colour themes for the home and the other tabs (Settings › 홈 화면).
enum AuraTheme: String, CaseIterable, Identifiable {
    case dream, twilight, ocean, blossom
    var id: String { rawValue }
    var title: String { ["dream": "몽환 (퍼플·블루·핑크)", "twilight": "황혼 (인디고·라벤더)", "ocean": "새벽 바다 (블루·민트)", "blossom": "벚꽃 (핑크·피치)"][rawValue]! }
    var colors: [Color] {
        switch self {
        case .dream: return [Color(hex: "#8B5CF6"), Color(hex: "#60A5FA"), Color(hex: "#F472B6"), Color(hex: "#A78BFA")]
        case .twilight: return [Color(hex: "#6366F1"), Color(hex: "#C4B5FD"), Color(hex: "#818CF8"), Color(hex: "#E9D5FF")]
        case .ocean: return [Color(hex: "#3B82F6"), Color(hex: "#5EEAD4"), Color(hex: "#93C5FD"), Color(hex: "#A5F3FC")]
        case .blossom: return [Color(hex: "#F9A8D4"), Color(hex: "#FDBA74"), Color(hex: "#F0ABFC"), Color(hex: "#FBCFE8")]
        }
    }
}

/// Soft, low-contrast colour fields behind the glass that drift very slowly (about a minute per loop),
/// so the glass has something to refract without the background drawing the eye.
struct AuraBackground: View {
    @Environment(\.colorScheme) var scheme
    @Environment(\.accessibilityReduceMotion) var reduceMotion
    @AppStorage("aura-on") var on = true
    @AppStorage("aura-theme") var theme = AuraTheme.dream.rawValue
    @AppStorage("aura-motion") var motion = true

    var body: some View {
        let colors = (AuraTheme(rawValue: theme) ?? .dream).colors
        let strength = scheme == .dark ? 0.30 : 0.20
        ZStack {
            Color(.systemGroupedBackground)
            if on {
                TimelineView(.animation(minimumInterval: 1.0 / 12, paused: !motion || reduceMotion)) { ctx in
                    let t = motion && !reduceMotion ? ctx.date.timeIntervalSinceReferenceDate : 0
                    GeometryReader { g in
                        ZStack {
                            ForEach(0..<4, id: \.self) { i in
                                let period = [70.0, 90.0, 110.0, 80.0][i], phase = Double(i) * 1.7
                                let a = t / period * 2 * .pi + phase
                                let base = [CGPoint(x: 0.15, y: 0.15), CGPoint(x: 0.85, y: 0.2), CGPoint(x: 0.75, y: 0.9), CGPoint(x: 0.2, y: 0.85)][i]
                                let center = UnitPoint(x: base.x + 0.12 * cos(a), y: base.y + 0.10 * sin(a * 0.8))
                                RadialGradient(colors: [colors[i].opacity(strength), colors[i].opacity(0)], center: center, startRadius: 0,
                                               endRadius: max(g.size.width, g.size.height) * 0.58)
                            }
                        }
                    }
                }
            }
        }
        .ignoresSafeArea()
    }
}
