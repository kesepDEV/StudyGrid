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
            LockScreenFocus(state: ctx.state).padding(18).activityBackgroundTint(Color.black.opacity(0.55)).activitySystemActionForegroundColor(.white)
        } dynamicIsland: { ctx in
            let tint = Color(hex: ctx.state.color)
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) { Label(ctx.state.subject, systemImage: "circle.fill").foregroundStyle(tint).font(.headline) }
                DynamicIslandExpandedRegion(.trailing) { Elapsed(state: ctx.state).font(.title2.monospacedDigit()).frame(width: 110) }
                DynamicIslandExpandedRegion(.bottom) { if let p = ctx.state.plan { Text(p).font(.caption).foregroundStyle(.secondary).lineLimit(1) } }
            } compactLeading: {
                Circle().fill(tint).frame(width: 10, height: 10)
            } compactTrailing: {
                Elapsed(state: ctx.state).monospacedDigit().frame(width: 56)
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

struct LockScreenFocus: View {
    let state: FocusAttributes.ContentState
    var body: some View {
        let tint = Color(hex: state.color)
        HStack(alignment: .center, spacing: 16) {
            VStack(alignment: .leading, spacing: 6) {
                HStack(spacing: 8) {
                    Circle().fill(tint).frame(width: 10, height: 10)
                    Text(state.subject + (state.paused ? " · 일시정지" : " 집중 중")).font(.headline)
                }
                if let p = state.plan { Text(p).font(.subheadline).foregroundStyle(.secondary).lineLimit(1) }
                Text("오늘 " + hm(state.todayMinutes) + (state.goalMinutes > 0 ? " · 목표 " + hm(state.goalMinutes) : "")).font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            Elapsed(state: state).font(.system(size: 40, weight: .light, design: .rounded)).monospacedDigit().multilineTextAlignment(.trailing).frame(maxWidth: 170, alignment: .trailing)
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
            VStack(alignment: .leading, spacing: 6) { Text("StudyGrid").font(.headline); Text("앱을 한 번 열면 오늘 공부가 여기 표시돼요.").font(.caption).foregroundStyle(.secondary) }
        }
    }
    static func key(_ d: Date) -> String { let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyy-MM-dd"; return f.string(from: d) }
}
