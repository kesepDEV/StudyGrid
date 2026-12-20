import WidgetKit
import UIKit
import SwiftUI
import ActivityKit

@main struct StudyGridWidgets: WidgetBundle {
    var body: some Widget { FocusLiveActivity(); TodayWidget(); RemainingBarWidget(); RemainingRingWidget() }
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

// MARK: Home Screen and Lock Screen widget

struct TodayEntry: TimelineEntry { let date: Date; let snap: WidgetSnapshot? }

struct TodayProvider: TimelineProvider {
    func placeholder(in context: Context) -> TodayEntry { TodayEntry(date: .now, snap: nil) }
    func getSnapshot(in context: Context, completion: @escaping (TodayEntry) -> Void) { completion(TodayEntry(date: .now, snap: WidgetSnapshot.load())) }
    /// The app reloads the widget on every change; between changes, one entry every 10 minutes keeps
    /// "what's next", the plan ring and the day ribbon moving.
    func getTimeline(in context: Context, completion: @escaping (Timeline<TodayEntry>) -> Void) {
        let snap = WidgetSnapshot.load(), now = Date()
        let entries = (0..<12).map { TodayEntry(date: now.addingTimeInterval(Double($0) * 600), snap: snap) }
        completion(Timeline(entries: entries, policy: .atEnd))
    }
}

struct TodayWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "today", provider: TodayProvider()) { e in
            TodayWidgetView(entry: e).containerBackground(for: .widget) { WidgetBackdrop() }
        }
        .configurationDisplayName("오늘 공부")
        .description("오늘 공부 시간, 집중 타이머, 다음 계획과 일정")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge, .systemExtraLarge, .accessoryCircular, .accessoryRectangular, .accessoryInline])
    }
}

/// Light and dark at once: the system picks per widget as the Home Screen switches.
private func dynamic(_ light: UIColor, _ dark: UIColor) -> Color { Color(uiColor: UIColor { $0.userInterfaceStyle == .dark ? dark : light }) }
private func rgb(_ hex: UInt32, _ a: CGFloat = 1) -> UIColor { UIColor(red: CGFloat(hex >> 16 & 255) / 255, green: CGFloat(hex >> 8 & 255) / 255, blue: CGFloat(hex & 255) / 255, alpha: a) }
private let ink = dynamic(rgb(0x1C1B2E), rgb(0xF2F0FF))
private let mute = dynamic(rgb(0x5B5873), rgb(0xB3AED3))
private let line = dynamic(rgb(0x1C1B2E, 0.10), rgb(0xFFFFFF, 0.12))
private let paper = dynamic(rgb(0xFFFFFF), rgb(0x17142A))
/// A subject colour, a step lighter on the dark backdrop so it reads.
private func vivid(_ hex: String) -> Color {
    var v: UInt64 = 0; Scanner(string: hex.trimmingCharacters(in: CharacterSet(charactersIn: "#"))).scanHexInt64(&v)
    let base = rgb(UInt32(v & 0xFFFFFF))
    var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0; base.getRed(&r, green: &g, blue: &b, alpha: &a)
    let light = UIColor(red: r + (1 - r) * 0.28, green: g + (1 - g) * 0.28, blue: b + (1 - b) * 0.28, alpha: 1)
    return dynamic(base, light)
}
private let indigo = vivid("#6366F1")

/// The same dreamy purple · blue · pink as the app's home, kept light so the text reads.
struct WidgetBackdrop: View {
    @Environment(\.widgetFamily) var family
    @Environment(\.colorScheme) var scheme
    var body: some View {
        switch family {
        case .accessoryCircular, .accessoryRectangular, .accessoryInline: AccessoryWidgetBackground()
        default:
            if scheme == .dark {
                ZStack {
                    Color(hex: "#17142A")
                    RadialGradient(colors: [Color(hex: "#8B5CF6").opacity(0.34), .clear], center: .topLeading, startRadius: 0, endRadius: 240)
                    RadialGradient(colors: [Color(hex: "#3B82F6").opacity(0.22), .clear], center: .topTrailing, startRadius: 0, endRadius: 260)
                    RadialGradient(colors: [Color(hex: "#EC4899").opacity(0.20), .clear], center: .bottomTrailing, startRadius: 0, endRadius: 240)
                }
            } else {
                ZStack {
                    Color.white.opacity(0.9)
                    RadialGradient(colors: [Color(hex: "#A78BFA").opacity(0.32), .clear], center: .topLeading, startRadius: 0, endRadius: 240)
                    RadialGradient(colors: [Color(hex: "#60A5FA").opacity(0.24), .clear], center: .topTrailing, startRadius: 0, endRadius: 260)
                    RadialGradient(colors: [Color(hex: "#F472B6").opacity(0.24), .clear], center: .bottomTrailing, startRadius: 0, endRadius: 240)
                }
            }
        }
    }
}

/// What a widget shows at one moment, worked out from the app's snapshot and the entry's time.
private struct Today {
    let s: WidgetSnapshot
    let now: Date
    var fresh: Bool { s.day == TodayWidgetView.key(now) }
    var minutes: Int { fresh ? s.todayMinutes : 0 }
    var percent: Int { s.goalMinutes > 0 ? minutes * 100 / s.goalMinutes : 0 }
    var fraction: Double { s.goalMinutes > 0 ? min(1, Double(minutes) / Double(s.goalMinutes)) : 0 }
    var subjects: [WidgetSnapshot.Item] { fresh ? s.subjects : [] }
    var runs: [WidgetSnapshot.Run] { fresh ? (s.runs ?? []) : [] }
    var running: Bool { s.running != nil }
    var upcoming: [WidgetSnapshot.Upcoming] {
        (s.upcoming ?? []).filter { u in
            guard let t = u.time else { return fresh }
            return Calendar.current.isDate(t, inSameDayAs: now) && (u.event ? t.addingTimeInterval(1800) > now : t.addingTimeInterval(3600) > now)
        }
    }
    var next: WidgetSnapshot.Upcoming? { upcoming.first }
    var planFraction: Double? {
        guard let a = s.planStart, let b = s.planEnd, b > a else { return nil }
        return min(1, max(0, now.timeIntervalSince(a) / b.timeIntervalSince(a)))
    }
    var planLeft: Int? { s.planEnd.map { max(0, Int($0.timeIntervalSince(now) / 60)) } }
}

private func clock(_ d: Date?) -> String { guard let d else { return "–" }; let f = DateFormatter(); f.dateFormat = "HH:mm"; return f.string(from: d) }
private func shortHM(_ m: Int) -> String { "\(m / 60):" + String(format: "%02d", m % 60) }
/// "4시간 13분" with the numbers large and the units small.
private func bigHM(_ m: Int, _ size: CGFloat) -> Text {
    let num = Font.system(size: size, weight: .semibold, design: .rounded), unit = Font.system(size: size * 0.42, weight: .semibold)
    if m < 60 { return Text("\(m)").font(num) + Text("분").font(unit) }
    return Text("\(m / 60)").font(num) + Text("시간 ").font(unit) + (m % 60 > 0 ? Text("\(m % 60)").font(num) + Text("분").font(unit) : Text(""))
}

private struct Ring: View {
    var value: Double, color: Color, width: CGFloat
    var body: some View {
        ZStack {
            Circle().stroke(color.opacity(0.16), lineWidth: width)
            Circle().trim(from: 0, to: max(0.001, min(1, value))).stroke(color, style: StrokeStyle(lineWidth: width, lineCap: .round)).rotationEffect(.degrees(-90))
        }
        .padding(width / 2)
    }
}

/// Elapsed focus time that the system keeps ticking, or a still number while paused.
private struct FocusTime: View {
    let s: WidgetSnapshot
    var body: some View {
        if s.runningPaused || s.runningStart == nil {
            Text(s.runningPaused ? "일시정지" : "집중 중")
        } else {
            Text(timerInterval: s.runningStart!...Date.distantFuture, countsDown: false)
        }
    }
}

private struct SubjectDot: View {
    let color: String, size: CGFloat
    var body: some View { Circle().fill(vivid(color)).frame(width: size, height: size) }
}

struct TodayWidgetView: View {
    let entry: TodayEntry
    @Environment(\.widgetFamily) var family
    var body: some View {
        Group {
            if let s = entry.snap {
                let t = Today(s: s, now: entry.date)
                switch family {
                case .systemSmall: if t.running { SmallFocus(t: t) } else { SmallRest(t: t) }
                case .systemMedium: if t.running { MediumFocus(t: t) } else { MediumRest(t: t) }
                case .systemLarge: LargeToday(t: t)
                case .systemExtraLarge: HStack(spacing: 20) { LargeToday(t: t, list: false); Divider(); UpcomingList(t: t, rows: 7, header: true).frame(maxHeight: .infinity, alignment: .top) }
                case .accessoryCircular: LockCircle(t: t)
                case .accessoryRectangular: LockRect(t: t)
                case .accessoryInline: LockInline(t: t)
                default: SmallRest(t: t)
                }
            } else {
                Empty()
            }
        }
        .foregroundStyle(ink)
        .widgetURL(URL(string: "studygrid://today"))
    }
    static func key(_ d: Date) -> String { let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyy-MM-dd"; return f.string(from: d) }
}

private struct Empty: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("StudyGrid").font(.headline)
            Text("앱을 한 번 열면 오늘 공부가 여기 표시돼요.").font(.caption).foregroundStyle(mute)
            Spacer(minLength: 0)
            // For sideloaded installs: which app group the widget looked in, and whether it exists.
            Text((WidgetSnapshot.shared ? "공유 ✓ " : "공유 ✗ ") + WidgetSnapshot.group + " · 프로필 " + WidgetSnapshot.provisionedGroups().joined(separator: ","))
                .font(.system(size: 8)).foregroundStyle(mute.opacity(0.7)).lineLimit(3)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }
}

// MARK: Small

private struct SmallRest: View {
    let t: Today
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text("오늘").font(.system(size: 13, weight: .semibold)).foregroundStyle(mute)
                Spacer()
                if t.s.goalMinutes > 0 { Ring(value: t.fraction, color: indigo, width: 4).frame(width: 30, height: 30) }
            }
            bigHM(t.minutes, 34).lineLimit(1).minimumScaleFactor(0.6).padding(.top, 4)
            if t.s.goalMinutes > 0 { Text("목표 \(hm(t.s.goalMinutes))의 \(t.percent)%").font(.system(size: 12)).foregroundStyle(mute).padding(.top, 4).lineLimit(1) }
            Spacer(minLength: 0)
            Rectangle().fill(line).frame(height: 1).padding(.bottom, 7)
            if let n = t.next {
                (Text("다음 ").foregroundStyle(mute) + Text((n.time.map { clock($0) + " " } ?? "") + n.title)).font(.system(size: 12, weight: .medium)).lineLimit(1)
            } else {
                Text("오늘 남은 계획 없음").font(.system(size: 12)).foregroundStyle(mute).lineLimit(1)
            }
        }
    }
}

private struct SmallFocus: View {
    let t: Today
    var body: some View {
        let tint = vivid(t.s.running?.color ?? "#6366f1")
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 6) { SubjectDot(color: t.s.running?.color ?? "#6366f1", size: 8); Text(t.s.running?.name ?? "공부").font(.system(size: 13, weight: .semibold)).lineLimit(1) }
            Text(t.s.plan ?? "집중 중").font(.system(size: 12)).foregroundStyle(mute).lineLimit(1).padding(.top, 2)
            FocusTime(s: t.s).font(.system(size: 32, weight: .light, design: .rounded)).monospacedDigit().lineLimit(1).minimumScaleFactor(0.6).padding(.top, 10)
            Spacer(minLength: 0)
            if let a = t.s.planStart, let b = t.s.planEnd, b > a, !t.s.runningPaused {
                ProgressView(timerInterval: a...b, countsDown: false) { EmptyView() } currentValueLabel: { EmptyView() }.tint(tint)
                HStack { Text("계획 진행"); Spacer(); if let left = t.planLeft { Text(left > 0 ? "남은 \(hm(left))" : "시간 넘김") } }.font(.system(size: 11)).foregroundStyle(mute).padding(.top, 4)
            } else {
                ProgressView(value: t.fraction).tint(tint)
                Text("오늘 \(hm(t.minutes)) · \(t.percent)%").font(.system(size: 11)).foregroundStyle(mute).padding(.top, 4).lineLimit(1)
            }
        }
    }
}

// MARK: Medium

/// One concentric ring per subject (largest first), today's total in the middle.
private struct SubjectRings: View {
    let t: Today
    var body: some View {
        let list = Array(t.subjects.prefix(4))
        ZStack {
            if list.isEmpty { Ring(value: t.fraction, color: indigo, width: 7) }
            ForEach(Array(list.enumerated()), id: \.offset) { i, it in
                let value = (it.goal ?? 0) > 0 ? Double(it.minutes) / Double(it.goal!) : (t.minutes > 0 ? Double(it.minutes) / Double(t.minutes) : 0)
                Ring(value: value, color: vivid(it.color), width: 6).padding(CGFloat(i) * 8)
            }
            VStack(spacing: 0) {
                Text(shortHM(t.minutes)).font(.system(size: 17, weight: .semibold, design: .rounded))
                if t.s.goalMinutes > 0 { Text("\(t.percent)%").font(.system(size: 10)).foregroundStyle(mute) }
            }
        }
    }
}

private struct UpcomingRow: View {
    let u: WidgetSnapshot.Upcoming
    var detail = false
    var body: some View {
        HStack(spacing: 8) {
            Text(clock(u.time)).font(.system(size: 11).monospacedDigit()).foregroundStyle(mute).frame(width: 34, alignment: .leading)
            Capsule().fill(vivid(u.color)).frame(width: 3, height: 20)
            Text(u.title).font(.system(size: 13, weight: .medium)).lineLimit(1)
            Spacer(minLength: 4)
            if detail { Text(u.detail).font(.system(size: 11)).foregroundStyle(mute).lineLimit(1) }
            if let id = u.planId, let url = URL(string: "studygrid://start?plan=" + id) {
                Link(destination: url) {
                    Image(systemName: "play.fill").font(.system(size: 9, weight: .bold)).foregroundStyle(paper).frame(width: 24, height: 24).background(ink, in: Circle())
                }
                .accessibilityLabel(u.title + " 시작")
            }
        }
        .frame(height: 28)
    }
}

private struct UpcomingList: View {
    let t: Today
    var rows: Int
    var header = true
    var detail = false
    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            if header { Text("이어서 할 일").font(.system(size: 11, weight: .semibold)).foregroundStyle(mute) }
            let list = Array(t.upcoming.prefix(rows))
            if list.isEmpty { Text("오늘 남은 계획이나 일정이 없어요").font(.system(size: 12)).foregroundStyle(mute).padding(.top, 4) }
            ForEach(Array(list.enumerated()), id: \.offset) { _, u in UpcomingRow(u: u, detail: detail) }
        }
    }
}

private struct MediumRest: View {
    let t: Today
    var body: some View {
        HStack(spacing: 16) {
            SubjectRings(t: t).frame(width: 112, height: 112)
            UpcomingList(t: t, rows: 3).frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

private struct MediumFocus: View {
    let t: Today
    var body: some View {
        let tint = vivid(t.s.running?.color ?? "#6366f1")
        HStack(spacing: 16) {
            ZStack {
                Ring(value: t.planFraction ?? t.fraction, color: tint, width: 8)
                FocusTime(s: t.s).font(.system(size: 20, weight: .light, design: .rounded)).monospacedDigit().multilineTextAlignment(.center).lineLimit(1).minimumScaleFactor(0.6).padding(.horizontal, 14)
            }
            .frame(width: 112, height: 112)
            VStack(alignment: .leading, spacing: 5) {
                HStack(spacing: 6) { SubjectDot(color: t.s.running?.color ?? "#6366f1", size: 8); Text((t.s.running?.name ?? "공부") + (t.s.runningPaused ? " 일시정지" : " 집중 중")) }
                    .font(.system(size: 12, weight: .semibold)).foregroundStyle(tint)
                Text(t.s.plan ?? "자유 공부").font(.system(size: 16, weight: .semibold)).lineLimit(2)
                Text(detailLine).font(.system(size: 12)).foregroundStyle(mute).lineLimit(1)
                Rectangle().fill(line).frame(height: 1)
                if let n = t.next {
                    (Text("다음 ").foregroundStyle(mute) + Text((n.time.map { clock($0) + " " } ?? "") + n.title)).font(.system(size: 12)).lineLimit(1)
                } else {
                    Text("오늘 \(hm(t.minutes)) · 목표의 \(t.percent)%").font(.system(size: 12)).foregroundStyle(mute).lineLimit(1)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
    private var detailLine: String {
        var parts: [String] = []
        if let f = t.planFraction { parts.append("계획 \(Int(f * 100))%") }
        if let left = t.planLeft { parts.append(left > 0 ? "남은 \(hm(left))" : "시간 넘김") }
        if let target = t.s.target, target > 0 { parts.append("\(t.s.progress ?? 0)/\(target)") }
        return parts.isEmpty ? "오늘 \(hm(t.minutes))" : parts.joined(separator: " · ")
    }
}

// MARK: Large

/// The day's 288 five-minute cells as one strip, with a mark at the current time.
private struct Ribbon: View {
    let t: Today
    var body: some View {
        VStack(spacing: 4) {
            GeometryReader { g in
                let w = g.size.width / 288
                let c = Calendar.current.dateComponents([.hour, .minute], from: t.now)
                let slot = CGFloat((c.hour ?? 0) * 12) + CGFloat(c.minute ?? 0) / 5
                ZStack(alignment: .leading) {
                    RoundedRectangle(cornerRadius: 6, style: .continuous).fill(ink.opacity(0.06))
                    ForEach(Array(t.runs.enumerated()), id: \.offset) { _, r in
                        Rectangle().fill(vivid(r.color)).frame(width: max(1.5, CGFloat(r.to - r.from) * w)).offset(x: CGFloat(r.from) * w)
                    }
                    Rectangle().fill(ink).frame(width: 2).offset(x: slot * w - 1)
                }
                .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
            }
            .frame(height: 22)
            HStack { ForEach(["00", "06", "12", "18", "24"], id: \.self) { h in Text(h).font(.system(size: 10).monospacedDigit()).foregroundStyle(mute); if h != "24" { Spacer() } } }
        }
    }
}

private struct LargeToday: View {
    let t: Today
    var list = true
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(dateLine).font(.system(size: 12)).foregroundStyle(mute).lineLimit(1)
                Text(t.fresh ? (t.s.greeting ?? "오늘 \(hm(t.minutes))") : "새로운 하루예요").font(.system(size: 20, weight: .semibold)).lineLimit(1).minimumScaleFactor(0.7)
                if t.fresh, let sub = t.s.greetingSub { Text(sub).font(.system(size: 13)).foregroundStyle(mute).lineLimit(2) }
            }
            if t.running {
                HStack(spacing: 8) {
                    SubjectDot(color: t.s.running?.color ?? "#6366f1", size: 8)
                    Text((t.s.running?.name ?? "공부") + " · " + (t.s.plan ?? "집중 중")).font(.system(size: 13, weight: .semibold)).lineLimit(1)
                    Spacer(minLength: 4)
                    FocusTime(s: t.s).font(.system(size: 15, weight: .medium, design: .rounded)).monospacedDigit().multilineTextAlignment(.trailing).frame(width: 80, alignment: .trailing)
                }
                .padding(.horizontal, 10).padding(.vertical, 7)
                .background(vivid(t.s.running?.color ?? "#6366f1").opacity(0.12), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            }
            Ribbon(t: t)
            if !t.subjects.isEmpty {
                LazyVGrid(columns: [GridItem(.flexible(), spacing: 18), GridItem(.flexible())], alignment: .leading, spacing: 6) {
                    ForEach(Array(t.subjects.prefix(4).enumerated()), id: \.offset) { _, it in
                        HStack(spacing: 6) {
                            SubjectDot(color: it.color, size: 7)
                            Text(it.name).lineLimit(1)
                            Spacer(minLength: 2)
                            Text(shortHM(it.minutes) + ((it.goal ?? 0) > 0 ? " / " + shortHM(it.goal!) : "")).foregroundStyle(mute)
                        }
                        .font(.system(size: 12))
                    }
                }
            }
            if list {
                Rectangle().fill(line).frame(height: 1)
                UpcomingList(t: t, rows: t.running ? 2 : 3, header: false, detail: true)
            }
            Spacer(minLength: 0)
        }
    }
    private var dateLine: String {
        let f = DateFormatter(); f.locale = Locale(identifier: "ko_KR"); f.dateFormat = "M월 d일 EEEE"
        return f.string(from: t.now) + " · 오늘 \(hm(t.minutes))"
    }
}

// MARK: Lock Screen

private struct LockCircle: View {
    let t: Today
    var body: some View {
        Gauge(value: t.fraction) {
            Text("목표")
        } currentValueLabel: {
            Text("\(t.percent)%").font(.system(size: 14, weight: .semibold))
        }
        .gaugeStyle(.accessoryCircularCapacity)
        .widgetAccentable()
    }
}

private struct LockRect: View {
    let t: Today
    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            if t.running {
                Text((t.s.running?.name ?? "공부") + (t.s.runningPaused ? " 일시정지" : " 집중 중")).font(.system(size: 13, weight: .semibold)).widgetAccentable().lineLimit(1)
                FocusTime(s: t.s).font(.system(size: 22, weight: .light, design: .rounded)).monospacedDigit().lineLimit(1)
                if let a = t.s.planStart, let b = t.s.planEnd, b > a, !t.s.runningPaused {
                    ProgressView(timerInterval: a...b, countsDown: false) { EmptyView() } currentValueLabel: { EmptyView() }
                }
            } else {
                Text("오늘 " + hm(t.minutes)).font(.system(size: 15, weight: .semibold)).widgetAccentable().lineLimit(1)
                if let n = t.next { Text("다음 " + (n.time.map { clock($0) + " " } ?? "") + n.title).font(.system(size: 13)).lineLimit(2) }
                else { Text("목표의 \(t.percent)%").font(.system(size: 13)) }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

private struct LockInline: View {
    let t: Today
    var body: some View {
        if t.running, let start = t.s.runningStart, !t.s.runningPaused {
            Text((t.s.running?.name ?? "공부") + " ") + Text(timerInterval: start...Date.distantFuture, countsDown: false)
        } else if let n = t.next {
            Text("공부 \(shortHM(t.minutes)) · 다음 " + (n.time.map { clock($0) + " " } ?? "") + n.title)
        } else {
            Text("오늘 공부 " + hm(t.minutes))
        }
    }
}

// MARK: Time left today

struct RemainingEntry: TimelineEntry { let date: Date; let snap: WidgetSnapshot? }

/// One entry a minute for three hours: the count, the bar and the line move without the app.
struct RemainingProvider: TimelineProvider {
    func placeholder(in context: Context) -> RemainingEntry { RemainingEntry(date: .now, snap: nil) }
    func getSnapshot(in context: Context, completion: @escaping (RemainingEntry) -> Void) { completion(RemainingEntry(date: .now, snap: WidgetSnapshot.load())) }
    func getTimeline(in context: Context, completion: @escaping (Timeline<RemainingEntry>) -> Void) {
        let snap = WidgetSnapshot.load()
        let start = Calendar.current.date(bySetting: .second, value: 0, of: .now) ?? .now
        let minute = Calendar.current.dateInterval(of: .minute, for: .now)?.start ?? start
        let entries = (0..<180).map { RemainingEntry(date: minute.addingTimeInterval(Double($0) * 60), snap: snap) }
        completion(Timeline(entries: entries, policy: .atEnd))
    }
}

struct RemainingBarWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "remaining-bar", provider: RemainingProvider()) { e in
            RemainingBarView(entry: e).foregroundStyle(ink).containerBackground(for: .widget) { WidgetBackdrop() }.widgetURL(URL(string: "studygrid://today"))
        }
        .configurationDisplayName("오늘 남은 시간 · 막대")
        .description("자정까지 남은 시간과 지금에 맞는 한마디")
        .supportedFamilies([.systemSmall])
    }
}

struct RemainingRingWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "remaining-ring", provider: RemainingProvider()) { e in
            RemainingRingView(entry: e).foregroundStyle(ink).containerBackground(for: .widget) { WidgetBackdrop() }.widgetURL(URL(string: "studygrid://today"))
        }
        .configurationDisplayName("오늘 남은 시간 · 링")
        .description("자정까지 남은 시간을 링으로, 지금에 맞는 한마디와 함께")
        .supportedFamilies([.systemSmall])
    }
}

private func minutesLeft(_ now: Date) -> Int {
    let end = Calendar.current.startOfDay(for: now).addingTimeInterval(86400)
    return max(0, Int(end.timeIntervalSince(now) / 60))
}

/// The assistant's line: by the hour, today's goal, what is next and whether a session is running.
/// The pick holds for half an hour (same rules as the Android widgets).
private func assistantLine(_ s: WidgetSnapshot?, _ now: Date) -> String {
    let h = Calendar.current.component(.hour, from: now)
    let fresh = s.map { $0.day == TodayWidgetView.key(now) } ?? false
    let minutes = fresh ? (s?.todayMinutes ?? 0) : 0, goal = s?.goalMinutes ?? 0
    let goalLeft = max(0, goal - minutes), dayLeft = minutesLeft(now)
    let next = (s?.upcoming ?? []).first { u in u.time.map { Calendar.current.isDate($0, inSameDayAs: now) && $0.addingTimeInterval(u.event ? 1800 : 3600) > now } ?? fresh }
    let soon = next?.time.map { $0.timeIntervalSince(now) >= 0 && $0.timeIntervalSince(now) <= 45 * 60 } ?? false
    let subject = s?.running?.name ?? "공부"
    let elapsed = s?.runningStart.map { Int(now.timeIntervalSince($0) / 60) } ?? 0
    let pool: [String]
    if s?.running != nil && s?.runningPaused == true {
        pool = ["잠깐 쉬는 중이에요. 다시 시작할 땐 천천히.", "쉬는 것도 계획이에요. 5분 뒤에 이어가요."]
    } else if s?.running != nil {
        pool = ["\(subject) 집중 중. 이 흐름 그대로 가요.", "지금 잘 되고 있어요. 물 한 잔은 챙겨요.", "\(subject) \(hm(elapsed))째예요. 끝나면 5분 쉬어요."]
    } else if soon, let n = next {
        pool = ["곧 \(clock(n.time)) \(n.title). 미리 준비해둘까요?", "\(clock(n.time)) \(n.title)까지 조금 남았어요. 짧게 복습 하나?"]
    } else if goal > 0 && goalLeft == 0 && h >= 12 {
        pool = ["오늘 목표 달성! 남은 시간은 여유 있게.", "목표 끝냈어요. 오늘은 가볍게 복습만 해도 충분해요."]
    } else if h < 5 {
        pool = ["늦었어요. 오늘은 여기까지 하고 자요.", "잠도 공부예요. 내일 아침에 이어가요."]
    } else if h < 9 {
        pool = ["좋은 아침이에요. 첫 블록은 가볍게 시작해요.", "아침 머리가 제일 맑아요. 어려운 과목 먼저 해볼까요?"]
    } else if h < 12 {
        pool = ["오전이 아직 남았어요. 한 블록 더 할 수 있어요.", "점심 전에 한 과목 끝내볼까요?"]
    } else if h < 14 {
        pool = ["점심 지났어요. 오후 첫 블록 시작해볼까요?", "식곤증 오기 전에 가벼운 과목부터 해요."]
    } else if h < 18 {
        pool = ["오후가 길어요. " + (next.map { "\($0.title) 한 블록이면 딱이에요." } ?? "한 블록이면 딱이에요."), "하루의 절반이 지났어요. 남은 시간 충분해요."]
    } else if h < 21 {
        pool = goalLeft > 0 ? ["저녁이에요. 오늘 목표까지 \(hm(goalLeft)) 남았어요.", "저녁 먹고 한 번 더 집중해봐요."] : ["저녁이에요. 오늘 한 만큼 잘하고 있어요.", "저녁엔 복습이 잘 들어가요."]
    } else if h < 23 {
        if goalLeft > 0 && goalLeft <= dayLeft - 60 { pool = ["목표까지 \(hm(goalLeft)). 오늘 안에 충분히 끝나요.", "조금만 더 하면 오늘 목표예요."] }
        else if goalLeft > 0 { pool = ["목표는 내일로 넘겨도 괜찮아요. 오늘 한 만큼 잘했어요.", "남은 건 내일 계획에 옮겨둘까요?"] }
        else { pool = ["오늘 정말 잘했어요. 이제 정리할 시간.", "오늘 기록 한 번 보고 마무리해요."] }
    } else {
        pool = ["오늘 수고했어요. 내일 계획만 잡고 자요.", "자정까지 \(hm(dayLeft)). 오늘은 여기서 마무리해요."]
    }
    return pool[Int(now.timeIntervalSince1970 / 1800) % pool.count]
}

private struct RemainingBarView: View {
    let entry: RemainingEntry
    var body: some View {
        let left = minutesLeft(entry.date)
        VStack(alignment: .leading, spacing: 0) {
            Text("오늘 남은 시간").font(.system(size: 12, weight: .semibold)).foregroundStyle(mute)
            bigHM(left, 32).lineLimit(1).minimumScaleFactor(0.6).padding(.top, 4)
            GeometryReader { g in
                ZStack(alignment: .leading) {
                    Capsule().fill(ink.opacity(0.08))
                    Capsule().fill(LinearGradient(colors: [vivid(left < 120 ? "#A78BFA" : "#A78BFA"), vivid(left < 120 ? "#F472B6" : "#60A5FA")], startPoint: .leading, endPoint: .trailing))
                        .frame(width: max(6, g.size.width * (1 - Double(left) / 1440)))
                }
            }
            .frame(height: 6).padding(.top, 10)
            HStack { Text("지금 " + clock(entry.date)); Spacer(); Text("자정까지") }.font(.system(size: 10)).foregroundStyle(mute).padding(.top, 4)
            Spacer(minLength: 0)
            Text(assistantLine(entry.snap, entry.date)).font(.system(size: 12, weight: .medium)).lineLimit(2).minimumScaleFactor(0.85).fixedSize(horizontal: false, vertical: true)
        }
    }
}

private struct RemainingRingView: View {
    let entry: RemainingEntry
    var body: some View {
        let left = minutesLeft(entry.date)
        VStack(spacing: 0) {
            ZStack {
                Ring(value: Double(left) / 1440, color: vivid(left < 120 ? "#F472B6" : "#8B5CF6"), width: 8)
                VStack(spacing: 2) {
                    Text(shortHM(left)).font(.system(size: 22, weight: .semibold, design: .rounded))
                    Text("남음").font(.system(size: 10)).foregroundStyle(mute)
                }
            }
            .frame(width: 88, height: 88)
            Spacer(minLength: 4)
            Text(assistantLine(entry.snap, entry.date)).font(.system(size: 12, weight: .medium)).multilineTextAlignment(.center).lineLimit(2).minimumScaleFactor(0.85)
        }
        .frame(maxWidth: .infinity)
    }
}
