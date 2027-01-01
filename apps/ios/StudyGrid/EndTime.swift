import SwiftUI
import UserNotifications

/// A timer that ran this long without a pause was probably forgotten (same rule as the web and Android).
enum LongRun {
    static let limit: Int64 = 4 * 3_600_000
    private static let id = "long-run"
    /// Asks once, then keeps one local notification set for four hours into the open stretch.
    static func schedule(_ r: Running?) {
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: [id])
        guard let since = r?.since else { return }
        let wait = Double(since + limit - Clock.now) / 1000
        guard wait > 1 else { return }
        center.requestAuthorization(options: [.alert, .sound]) { ok, _ in
            guard ok else { return }
            let c = UNMutableNotificationContent()
            c.title = "아직 공부 중이에요?"; c.body = "타이머가 4시간 넘게 쉬지 않고 돌고 있어요. 열어서 끝난 시각을 정할 수 있어요."
            center.add(UNNotificationRequest(identifier: id, content: c, trigger: UNTimeIntervalNotificationTrigger(timeInterval: wait, repeats: false)))
        }
    }
}

/// Cuts a session that ran on after the studying stopped: a forgotten timer before it is saved, or a saved record.
struct EndTimeSheet: View {
    @Environment(\.dismiss) private var dismiss
    let title: String, subject: String, start: Int64, end: Int64
    var save: (Int64) -> Void
    var all: (() -> Void)?
    @State var picked = Date()

    private func date(_ ms: Int64) -> Date { Date(timeIntervalSince1970: Double(ms) / 1000) }
    var body: some View {
        let chosen = min(end, max(start + 60_000, Int64(picked.timeIntervalSince1970 * 1000)))
        NavigationStack {
            Form {
                Section {
                    LabeledContent("과목", value: subject)
                    LabeledContent("시작", value: date(start).formatted(date: .abbreviated, time: .shortened))
                    if end - start > 60_000 { DatePicker("실제로 끝난 시각", selection: $picked, in: date(start + 60_000)...date(end)) }
                    LabeledContent("남는 기록", value: hm(Double(chosen - start) / 60000))
                }
                Section {
                    HStack { ForEach([1, 2, 3], id: \.self) { h in if start + Int64(h) * 3_600_000 < end { Button("\(h)시간만") { picked = date(start + Int64(h) * 3_600_000) }.buttonStyle(.bordered) } } }
                    if let all { Button("지금까지 전부 기록") { all(); dismiss() } }
                }
            }
            .navigationTitle(title).navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("취소") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) { Button("이 시각까지만") { save(chosen); dismiss() } }
            }
        }
        .presentationDetents([.medium, .large])
        .onAppear { picked = date(end) }
    }
}

/// Asks when a long-running timer really ended. Ambient covers the home screen, so each presents its own copy.
struct TimerGuard: ViewModifier {
    @EnvironmentObject var model: AppModel
    let ambient: Bool
    func body(content: Content) -> some View {
        content.sheet(item: Binding(get: { model.ending.flatMap { $0.ambient == ambient ? $0 : nil } }, set: { if $0 == nil { model.ending = nil } })) { e in
            EndTimeSheet(title: "언제까지 공부했어요?", subject: model.data.subject(e.run.subject)?.name ?? "공부", start: e.run.origin, end: e.at,
                         save: { model.finish(at: $0) }, all: { model.finish() })
        }
    }
}
struct Ending: Identifiable { var run: Running, at: Int64, ambient: Bool; var id: String { run.id } }

struct LongRunCard: View {
    @EnvironmentObject var model: AppModel
    var body: some View {
        TimelineView(.periodic(from: .now, by: 60)) { _ in
            if let r = model.running, let s = r.since, model.forgotten {
                Card {
                    HStack(spacing: 14) {
                        Text("\(model.data.subject(r.subject)?.name ?? "공부") 타이머가 \(hm(Double(Clock.now - s) / 60000))째 쉬지 않고 돌고 있어요. 아직 공부 중인가요?").font(.subheadline)
                        Spacer(minLength: 0)
                        Button("공부 중") { model.stillHere() }.buttonStyle(.bordered)
                        Button("끝난 시각 정하기") { model.askEnd() }.buttonStyle(.borderedProminent)
                    }
                }
            }
        }
    }
}
