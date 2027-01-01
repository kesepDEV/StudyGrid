import SwiftUI

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication, supportedInterfaceOrientationsFor window: UIWindow?) -> UIInterfaceOrientationMask {
        ProcessInfo.processInfo.arguments.contains("-landscape") ? .landscape : .all
    }
}

@main struct StudyGridApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate
    @StateObject private var model = AppModel.shared()
    @StateObject private var calendar = CalendarFeed()
    @StateObject private var spotify = SpotifyLink()
    @StateObject private var live = LiveInbox()
    @Environment(\.scenePhase) private var phase

    init() {
        FocusControl.stop = { await AppModel.shared().fromLockScreen { AppModel.shared().finish() } }
        FocusControl.togglePause = {
            let m = AppModel.shared()
            await m.fromLockScreen { if m.running?.since == nil { m.resume() } else { m.pause() } }
        }
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(model)
                .environmentObject(calendar)
                .environmentObject(spotify)
                .environmentObject(live)
                .environment(\.locale, Locale(identifier: "ko_KR"))
                .onChange(of: phase) { _, p in model.active = (p == .active); if p == .active { model.refreshGlance() } }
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
    @EnvironmentObject var calendar: CalendarFeed
    @EnvironmentObject var spotify: SpotifyLink
    @EnvironmentObject var live: LiveInbox
    @State var section: Pane = {
        let args = ProcessInfo.processInfo.arguments
        if let i = args.firstIndex(of: "-screen"), i + 1 < args.count { return Pane(rawValue: args[i + 1]) ?? .today }
        return .today
    }()
    @State var day = Clock.key()

    var body: some View {
        // iPadOS shows these as the floating glass tab bar at the top (and a sidebar when asked for).
        TabView(selection: $section) {
            Tab(Pane.today.title, systemImage: Pane.today.icon, value: Pane.today) { NavigationStack { HomeView() } }
            Tab(Pane.plan.title, systemImage: Pane.plan.icon, value: Pane.plan) { NavigationStack { PlanView(day: $day) } }
            Tab(Pane.stats.title, systemImage: Pane.stats.icon, value: Pane.stats) { NavigationStack { StatsView() } }
            Tab(Pane.settings.title, systemImage: Pane.settings.icon, value: Pane.settings) { NavigationStack { SettingsView() } }
        }
        .tabViewStyle(.sidebarAdaptable)
        // Home Screen widget: studygrid://today opens the home, studygrid://start?plan=<id> starts that plan.
        .onOpenURL { url in
            guard url.scheme == "studygrid" else { return }
            if url.host == "start", let id = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems?.first(where: { $0.name == "plan" })?.value,
               let p = model.data.plans.first(where: { $0.id == id }) {
                if model.running?.planId != p.id { model.start(p.subject, plan: p.id) }
                section = .today
            } else if url.host == "today" { section = .today }
        }
        .tint(Color(hex: "#6366f1"))
        .task {
            // Background chores while the app is open: LIVE requests, Spotify, the calendar.
            guard !model.demo else { return }
            var tick = 0
            while !Task.isCancelled {
                if model.active {
                    await live.poll(model)
                    if tick % 2 == 0 { await spotify.poll() }
                    if tick % 20 == 0 { await calendar.refresh(model) }
                }
                tick += 1
                try? await Task.sleep(nanoseconds: 3_000_000_000)
            }
        }
        .modifier(TimerGuard(ambient: false))
        .sheet(item: $live.request) { r in LiveRequestSheet(inbox: live, req: r) }
        .fullScreenCover(isPresented: Binding(get: { live.active != nil }, set: { if !$0 { live.active = nil } })) {
            if let id = live.active { LiveWebView(id: id, token: live.activeToken) { live.active = nil }.ignoresSafeArea().background(Color.black) }
        }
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
        .glassCard(26)
    }
}
