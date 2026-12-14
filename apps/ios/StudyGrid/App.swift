import SwiftUI

@main struct StudyGridApp: App {
    @StateObject private var model = AppModel()
    @Environment(\.scenePhase) private var phase

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(model)
                .onChange(of: phase) { _, p in model.active = (p == .active) }
                .onAppear {
                    // CI screenshots: -landscape turns the simulator sideways.
                    if ProcessInfo.processInfo.arguments.contains("-landscape"),
                       let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene {
                        scene.requestGeometryUpdate(.iOS(interfaceOrientations: .landscapeRight)) { _ in }
                    }
                }
        }
    }
}

enum Pane: String, CaseIterable, Identifiable {
    case today, plan, stats, settings
    var id: String { rawValue }
    var title: String { ["today": "오늘", "plan": "계획", "stats": "분석", "settings": "설정"][rawValue]! }
    var icon: String { ["today": "square.grid.3x3.fill", "plan": "checklist", "stats": "chart.bar.xaxis", "settings": "gearshape"][rawValue]! }
}

struct RootView: View {
    @EnvironmentObject var model: AppModel
    @State var section: Pane? = {
        let args = ProcessInfo.processInfo.arguments
        if let i = args.firstIndex(of: "-screen"), i + 1 < args.count { return Pane(rawValue: args[i + 1]) ?? .today }
        return .today
    }()
    @State var day = Clock.key()

    var body: some View {
        NavigationSplitView {
            List(selection: $section) {
                ForEach(Pane.allCases) { s in Label(s.title, systemImage: s.icon).tag(s) }
            }
            .navigationTitle("StudyGrid")
            .safeAreaInset(edge: .bottom) { AccountFooter().padding() }
        } detail: {
            NavigationStack {
                switch section ?? .today {
                case .today: TodayView(day: $day)
                case .plan: PlanView(day: $day)
                case .stats: StatsView()
                case .settings: SettingsView()
                }
            }
        }
        .tint(Color(hex: "#6366f1"))
        .alert("StudyGrid", isPresented: Binding(get: { model.message != nil }, set: { if !$0 { model.message = nil } })) {
            Button("확인", role: .cancel) {}
        } message: { Text(model.message ?? "") }
    }
}

/// Who is signed in and how sync is doing, at the foot of the sidebar.
struct AccountFooter: View {
    @EnvironmentObject var model: AppModel
    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: model.account == nil ? "person.crop.circle.badge.questionmark" : "person.crop.circle.fill")
                .font(.title2).foregroundStyle(.secondary)
            VStack(alignment: .leading, spacing: 2) {
                Text(model.account?.name ?? model.account?.email ?? "로그인 안 됨").font(.subheadline.weight(.medium)).lineLimit(1)
                Text(model.status).font(.caption).foregroundStyle(.secondary).lineLimit(1)
            }
            Spacer(minLength: 0)
        }
    }
}

/// The grouped card every screen is built from.
struct Card<Content: View>: View {
    var title: String?
    var trailing: AnyView?
    @ViewBuilder var content: Content
    init(_ title: String? = nil, trailing: AnyView? = nil, @ViewBuilder content: () -> Content) { self.title = title; self.trailing = trailing; self.content = content() }
    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            if title != nil || trailing != nil {
                HStack { if let title { Text(title).font(.headline) }; Spacer(); trailing }
            }
            content
        }
        .padding(20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }
}
