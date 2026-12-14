import Foundation
import ActivityKit
import WidgetKit

/// Keeps the Lock Screen Live Activity and the Home Screen widget in step with the app.
@MainActor final class Glance {
    static let shared = Glance()
    private var activity: Activity<FocusAttributes>?

    func update(model: AppModel) {
        let data = model.data, now = Clock.now, today = Clock.key()
        let totals = Core.shared.totals(data: model.live(now), from: today, to: today)
        let todayMinutes = Int(totals.values.reduce(0, +))
        let goal = data.courses.reduce(0) { $0 + (data.goals[$1.id] ?? 0) }
        let items = data.subjects.filter { (totals[$0.id] ?? 0) >= 1 }.sorted { (totals[$0.id] ?? 0) > (totals[$1.id] ?? 0) }
            .map { WidgetSnapshot.Item(name: $0.name, color: $0.color, minutes: Int(totals[$0.id] ?? 0)) }
        let r = model.running, s = data.subject(r?.subject)
        let start = r.map { Date(timeIntervalSince1970: Double(now - $0.elapsed(now)) / 1000) }
        WidgetSnapshot(day: today, todayMinutes: todayMinutes, goalMinutes: goal, subjects: items,
                       running: r.map { _ in WidgetSnapshot.Item(name: s?.name ?? "공부", color: s?.color ?? "#6366f1", minutes: 0) },
                       runningStart: start, runningPaused: r?.paused ?? false, updated: Date()).save()
        WidgetCenter.shared.reloadAllTimelines()

        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        guard let r, let start else {
            if let a = activity ?? Activity<FocusAttributes>.activities.first { Task { await a.end(nil, dismissalPolicy: .immediate) } }
            activity = nil; return
        }
        let state = FocusAttributes.ContentState(subject: s?.name ?? "공부", color: s?.color ?? "#6366f1", plan: data.plans.first { $0.id == r.planId }?.title,
                                                 start: start, paused: r.paused, pausedElapsed: Double(r.elapsed(now)) / 1000, todayMinutes: todayMinutes, goalMinutes: goal)
        let content = ActivityContent(state: state, staleDate: nil)
        if activity == nil { activity = Activity<FocusAttributes>.activities.first { $0.attributes.id == r.id } }
        for other in Activity<FocusAttributes>.activities where other.attributes.id != r.id { Task { await other.end(nil, dismissalPolicy: .immediate) } }
        if let a = activity, a.attributes.id == r.id { Task { await a.update(content) } }
        else { activity = try? Activity.request(attributes: FocusAttributes(id: r.id), content: content, pushType: nil) }
    }
}
