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

/// Soft fields of today's subject colours behind the glass, so the glass has something to refract.
struct AuraBackground: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.colorScheme) var scheme
    var body: some View {
        let today = Core.shared.totals(data: model.data, from: Clock.key(), to: Clock.key())
        let ranked = model.data.courses.sorted { (today[$0.id] ?? 0) > (today[$1.id] ?? 0) }.map(\.tint)
        let colors = (ranked + [Color(hex: "#6366f1"), Color(hex: "#0d9488"), Color(hex: "#db7c30"), Color(hex: "#3b82f6")]).prefix(4)
        let spots: [UnitPoint] = [UnitPoint(x: 0.06, y: 0.08), UnitPoint(x: 0.95, y: 0.14), UnitPoint(x: 0.72, y: 1.02), UnitPoint(x: 0.28, y: 0.96)]
        GeometryReader { g in
            ZStack {
                Color(.systemGroupedBackground)
                ForEach(Array(colors.enumerated()), id: \.offset) { i, c in
                    RadialGradient(colors: [c.opacity(scheme == .dark ? 0.42 : 0.34), c.opacity(0)], center: spots[i], startRadius: 0,
                                   endRadius: max(g.size.width, g.size.height) * 0.48)
                }
            }
        }
        .ignoresSafeArea()
    }
}
