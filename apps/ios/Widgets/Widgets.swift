import WidgetKit
import SwiftUI
import ActivityKit

@main struct StudyGridWidgets: WidgetBundle {
    var body: some Widget { FocusLiveActivity(); TodayWidget() }
}

private extension Color {
    init(hex: String) {
        var v: UInt64 = 0; Scanner(string: hex.trimmingCharacters(in: CharacterSet(charactersIn: "#"))).scanHexInt64(&v)
        self.init(.sRGB, red: Double((v >> 16) & 255) / 255, green: Double((v >> 8) & 255) / 255, blue: Double(v & 255) / 255)
    }
}
private func hm(_ m: Int) -> String { m >= 60 ? (m % 60 == 0 ? "\(m / 60)시간" : "\(m / 60)시간 \(m % 60)분") : "\(m)분" }

// MARK: Live Activity

struct FocusLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: FocusAttributes.self) { ctx in
            Group { if ctx.state.focusing { LockFocus(state: ctx.state) } else { LockIdle(state: ctx.state) } }
                .padding(18).activityBackgroundTint(Color.black.opacity(0.5)).activitySystemActionForegroundColor(.white)
        } dynamicIsland: { ctx in
            let tint = Color(hex: ctx.state.color)
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) { Label(ctx.state.focusing ? ctx.state.subject : "오늘", systemImage: "circle.fill").foregroundStyle(tint).font(.headline) }
                DynamicIslandExpandedRegion(.trailing) {
                    if ctx.state.focusing { Elapsed(state: ctx.state).font(.title2.monospacedDigit()).frame(width: 110) } else { Text(hm(ctx.state.todayMinutes)).font(.headline) }
                }
                DynamicIslandExpandedRegion(.bottom) { Text(ctx.state.plan ?? ctx.state.nextPlan ?? "").font(.caption).foregroundStyle(.secondary).lineLimit(1) }
            } compactLeading: {
                Circle().fill(tint).frame(width: 10, height: 10)
            } compactTrailing: {
                if ctx.state.focusing { Elapsed(state: ctx.state).monospacedDigit().frame(width: 56) } else { Text("\(ctx.state.plansDone)/\(ctx.state.plansTotal)") }
            } minimal: {
                Circle().fill(tint).frame(width: 10, height: 10)
            }
        }
    }
}

struct Elapsed: View {
    let state: FocusAttributes.ContentState
    var body: some View {
        if state.paused {
            let s = Int(state.pausedElapsed)
            Text(s >= 3600 ? String(format: "%d:%02d:%02d", s / 3600, s % 3600 / 60, s % 60) : String(format: "%d:%02d", s / 60, s % 60))
        } else {
            Text(timerInterval: state.start...Date.distantFuture, countsDown: false)
        }
    }
}

private struct Chip: View {
    let label: String, value: String
    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label).font(.caption2).opacity(0.6)
            Text(value).font(.caption.weight(.semibold)).lineLimit(1)
        }
        .padding(.horizontal, 10).padding(.vertical, 8).frame(maxWidth: .infinity, alignment: .leading)
        .background(.white.opacity(0.1), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
    }
}

/// Focusing: subject, timer, plan progress and time left, then what comes next.
struct LockFocus: View {
    let state: FocusAttributes.ContentState
    var body: some View {
        let tint = Color(hex: state.color)
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 8) { Circle().fill(tint).frame(width: 10, height: 10); Text(state.subject + (state.paused ? " · 일시정지" : " 집중 중")).font(.headline) }
                    if let p = state.plan { Text(p).font(.subheadline).opacity(0.75).lineLimit(1) }
                }
                Spacer()
                Elapsed(state: state).font(.system(size: 38, weight: .light, design: .rounded)).monospacedDigit().multilineTextAlignment(.trailing).frame(maxWidth: 170, alignment: .trailing)
                HStack(spacing: 8) {
                    Button(intent: PauseFocusIntent()) {
                        Image(systemName: state.paused ? "play.fill" : "pause.fill").font(.system(size: 15, weight: .semibold))
                            .frame(width: 40, height: 40).background(.white.opacity(0.18), in: Circle())
                    }
                    .accessibilityLabel(state.paused ? "다시 시작" : "일시정지")
                    Button(intent: StopFocusIntent()) {
                        Image(systemName: "stop.fill").font(.system(size: 15, weight: .semibold)).foregroundStyle(.black)
                            .frame(width: 40, height: 40).background(.white, in: Circle())
                    }
                    .accessibilityLabel("공부 종료")
                }
                .buttonStyle(.plain).padding(.leading, 6)
            }
            if let a = state.planStart, let b = state.planEnd, b > a {
                VStack(alignment: .leading, spacing: 5) {
                    if state.paused { ProgressView(value: min(1, Date().timeIntervalSince(a) / b.timeIntervalSince(a))).tint(tint) }
                    else { ProgressView(timerInterval: a...b, countsDown: false) { EmptyView() } currentValueLabel: { EmptyView() }.tint(tint) }
                    HStack {
                        if b > Date() && !state.paused { Text("남은 시간 ") + Text(timerInterval: Date()...b, countsDown: true) } else { Text(b > Date() ? "계획 진행 중" : "예상 시간을 넘겼어요") }
                        Spacer()
                        if state.target > 0 { Text("진도 \(state.progress) / \(state.target)") }
                    }
                    .font(.caption).monospacedDigit().opacity(0.75)
                }
            }
            HStack(spacing: 8) {
                Chip(label: "다음 계획", value: state.nextPlan.map { [state.nextPlanTime, $0].compactMap { $0 }.joined(separator: " ") } ?? "없음")
                Chip(label: "다음 일정", value: state.nextEvent.map { [state.nextEventTime, $0].compactMap { $0 }.joined(separator: " ") } ?? "없음")
                Chip(label: "오늘", value: hm(state.todayMinutes) + (state.goalMinutes > 0 ? " · \(state.todayMinutes * 100 / state.goalMinutes)%" : ""))
            }
        }
        .foregroundStyle(.white)
    }
}

/// Not focusing: today's plan count, total, the next plan and the next event.
struct LockIdle: View {
    let state: FocusAttributes.ContentState
    var body: some View {
        HStack(spacing: 16) {
            ZStack {
                Circle().stroke(.white.opacity(0.2), lineWidth: 7)
                Circle().trim(from: 0, to: state.plansTotal > 0 ? Double(state.plansDone) / Double(state.plansTotal) : 0)
                    .stroke(.white, style: StrokeStyle(lineWidth: 7, lineCap: .round)).rotationEffect(.degrees(-90))
                Text("\(state.plansDone)/\(state.plansTotal)").font(.caption.weight(.bold))
            }
            .frame(width: 56, height: 56)
            VStack(alignment: .leading, spacing: 3) {
                Text("오늘 계획 \(state.plansDone)/\(state.plansTotal) · \(hm(state.todayMinutes))").font(.headline)
                if let p = state.nextPlan { Text("다음 · " + [state.nextPlanTime, p].compactMap { $0 }.joined(separator: " ")).font(.subheadline).opacity(0.75).lineLimit(1) }
                if let e = state.nextEvent { Text("일정 · " + [state.nextEventTime, e].compactMap { $0 }.joined(separator: " ")).font(.subheadline).opacity(0.75).lineLimit(1) }
            }
            Spacer(minLength: 0)
            if state.goalMinutes > 0 {
                VStack(alignment: .trailing, spacing: 0) { Text("목표의").font(.caption).opacity(0.6); Text("\(state.todayMinutes * 100 / state.goalMinutes)%").font(.title2.weight(.semibold)) }
            }
        }
        .foregroundStyle(.white)
    }
}

// MARK: Home Screen widget

struct TodayEntry: TimelineEntry { let date: Date; let snap: WidgetSnapshot? }

struct TodayProvider: TimelineProvider {
    func placeholder(in context: Context) -> TodayEntry { TodayEntry(date: .now, snap: nil) }
    func getSnapshot(in context: Context, completion: @escaping (TodayEntry) -> Void) { completion(TodayEntry(date: .now, snap: WidgetSnapshot.load())) }
    func getTimeline(in context: Context, completion: @escaping (Timeline<TodayEntry>) -> Void) {
        completion(Timeline(entries: [TodayEntry(date: .now, snap: WidgetSnapshot.load())], policy: .after(.now.addingTimeInterval(15 * 60))))
    }
}

struct TodayWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "today", provider: TodayProvider()) { e in TodayWidgetView(entry: e).containerBackground(.fill.tertiary, for: .widget) }
            .configurationDisplayName("오늘 공부")
            .description("오늘 공부한 시간과 지금 집중 중인 과목")
            .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

struct TodayWidgetView: View {
    let entry: TodayEntry
    @Environment(\.widgetFamily) var family
    var body: some View {
        if let s = entry.snap, s.day == Self.key(entry.date) || s.running != nil {
            VStack(alignment: .leading, spacing: 8) {
                if let r = s.running {
                    HStack(spacing: 6) { Circle().fill(Color(hex: r.color)).frame(width: 8, height: 8); Text(r.name + (s.runningPaused ? " · 일시정지" : " 집중 중")).font(.caption.weight(.semibold)).lineLimit(1) }
                    if let start = s.runningStart, !s.runningPaused { Text(start, style: .timer).font(.title2.weight(.light)).monospacedDigit() }
                } else {
                    Text("오늘 공부").font(.caption.weight(.semibold)).foregroundStyle(.secondary)
                }
                Text(hm(s.todayMinutes)).font(.system(size: family == .systemSmall ? 28 : 34, weight: .semibold, design: .rounded)).minimumScaleFactor(0.6)
                if s.goalMinutes > 0 {
                    ProgressView(value: min(1, Double(s.todayMinutes) / Double(s.goalMinutes))).tint(Color(hex: "#6366f1"))
                    Text("목표 \(hm(s.goalMinutes)) · \(s.todayMinutes * 100 / s.goalMinutes)%").font(.caption2).foregroundStyle(.secondary)
                }
                if family != .systemSmall {
                    ForEach(Array(s.subjects.prefix(family == .systemLarge ? 6 : 2).enumerated()), id: \.offset) { _, i in
                        HStack { Circle().fill(Color(hex: i.color)).frame(width: 7, height: 7); Text(i.name).font(.caption); Spacer(); Text(hm(i.minutes)).font(.caption).foregroundStyle(.secondary) }
                    }
                }
                Spacer(minLength: 0)
            }
        } else {
            VStack(alignment: .leading, spacing: 6) {
                Text("StudyGrid").font(.headline)
                Text("앱을 한 번 열면 오늘 공부가 여기 표시돼요.").font(.caption).foregroundStyle(.secondary)
                // Diagnostics for sideloaded installs: which app group the widget tried and whether it exists.
                Text((WidgetSnapshot.shared ? "공유 ✓ " : "공유 ✗ ") + WidgetSnapshot.group + "\n" + (Bundle.main.bundleIdentifier ?? "") + " · 프로필 " + WidgetSnapshot.provisionedGroups().joined(separator: ",")).font(.system(size: 9)).foregroundStyle(.tertiary).lineLimit(4)
            }
        }
    }
    static func key(_ d: Date) -> String { let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyy-MM-dd"; return f.string(from: d) }
}
