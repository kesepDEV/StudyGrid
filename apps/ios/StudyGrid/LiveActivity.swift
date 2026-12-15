import Foundation
import ActivityKit
import WidgetKit
import UIKit

/// Keeps the Lock Screen Live Activity and the Home Screen widget in step with the app.
@MainActor final class Glance {
    static let shared = Glance()
    private var activity: Activity<FocusAttributes>?
    private weak var model: AppModel?
    /// Today's calendar, handed over by CalendarFeed.
    var events: [CalEvent] = [] { didSet { if let model { update(model: model) } } }
    static var lockScreenToday: Bool { UserDefaults.standard.object(forKey: "lockscreen-today") as? Bool ?? true }

    func update(model: AppModel) {
        self.model = model
        let data = model.data, nowMs = Clock.now, now = Date(), today = Clock.key()
        let totals = Core.shared.totals(data: model.live(nowMs), from: today, to: today)
        let todayMinutes = Int(totals.values.reduce(0, +))
        let goal = data.courses.reduce(0) { $0 + (data.goals[$1.id] ?? 0) }
        let items = data.subjects.filter { (totals[$0.id] ?? 0) >= 1 || (data.goals[$0.id] ?? 0) > 0 }
            .sorted { (totals[$0.id] ?? 0) > (totals[$1.id] ?? 0) }
            .map { WidgetSnapshot.Item(name: $0.name, color: $0.color, minutes: Int(totals[$0.id] ?? 0), goal: data.goals[$0.id]) }
        let r = model.running, s = data.subject(r?.subject)
        let start = r.map { Date(timeIntervalSince1970: Double(nowMs - $0.elapsed(nowMs)) / 1000) }
        let runPlan = data.plans.first { $0.id == r?.planId }
        let runPlanStart = runPlan.flatMap { p in start.map { $0.addingTimeInterval(-(data.spent(p))) } }
        let greeting = Greeting.make(model: model, events: events, now: now, name: UserDefaults.standard.string(forKey: "nickname") ?? "")
        WidgetSnapshot(day: today, todayMinutes: todayMinutes, goalMinutes: goal, subjects: items,
                       running: r.map { _ in WidgetSnapshot.Item(name: s?.name ?? "공부", color: s?.color ?? "#6366f1", minutes: 0) },
                       runningStart: start, runningPaused: r?.paused ?? false, updated: now,
                       plan: runPlan?.title, planStart: runPlanStart,
                       planEnd: runPlanStart.flatMap { st in runPlan.map { st.addingTimeInterval(Double($0.estimate) * 60) } },
                       progress: runPlan?.progress, target: runPlan?.target,
                       upcoming: upcoming(data: data, now: now, running: r?.planId), runs: runs(model: model, nowMs: nowMs, day: today),
                       greeting: greeting.title, greetingSub: greeting.subtitle).save()
        WidgetCenter.shared.reloadAllTimelines()

        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        let todays = data.plans.filter { $0.day == today }
        let hhmm = Clock.hhmm(now)
        let next = todays.filter { !$0.done && $0.id != r?.planId }.sorted { ($0.startTime ?? "99") < ($1.startTime ?? "99") }
            .first { ($0.startTime ?? "99") >= hhmm } ?? todays.first { !$0.done && $0.id != r?.planId && $0.startTime == nil }
        let event = events.first { !$0.allDay && $0.start > now && Calendar.current.isDate($0.start, inSameDayAs: now) }
        let plan = data.plans.first { $0.id == r?.planId }
        let planStart = plan.flatMap { p in start.map { $0.addingTimeInterval(-(data.spent(p))) } }
        let state = FocusAttributes.ContentState(
            focusing: r != nil, subject: s?.name ?? "공부", color: s?.color ?? "#6366f1", plan: plan?.title,
            start: start ?? now, paused: r?.paused ?? false, pausedElapsed: Double(r?.elapsed(nowMs) ?? 0) / 1000,
            planStart: planStart, planEnd: planStart.flatMap { st in plan.map { st.addingTimeInterval(Double($0.estimate) * 60) } },
            progress: plan?.progress ?? 0, target: plan?.target ?? 0, todayMinutes: todayMinutes, goalMinutes: goal,
            nextPlan: next?.title, nextPlanTime: next?.startTime, nextEvent: event?.title, nextEventTime: event.map { Clock.hhmm($0.start) },
            plansDone: todays.filter(\.done).count, plansTotal: todays.count)

        // Idle: only while something is left today and the person wants the day on the Lock Screen.
        let show = r != nil || (Self.lockScreenToday && (next != nil || event != nil))
        let existing = activity ?? Activity<FocusAttributes>.activities.first
        guard show else {
            for a in Activity<FocusAttributes>.activities { Task { await a.end(nil, dismissalPolicy: .immediate) } }
            activity = nil; return
        }
        let endOfDay = Calendar.current.startOfDay(for: now).addingTimeInterval(86400)
        let content = ActivityContent(state: state, staleDate: r != nil ? nil : endOfDay)
        for extra in Activity<FocusAttributes>.activities where extra.id != existing?.id { Task { await extra.end(nil, dismissalPolicy: .immediate) } }
        if let a = existing, a.activityState == .active || a.activityState == .stale {
            activity = a
            Task { await a.update(content) }
        } else if UIApplication.shared.applicationState == .active {
            // A Live Activity can only be started while the app is in front.
            activity = try? Activity.request(attributes: FocusAttributes(id: "today"), content: content, pushType: nil)
        }
    }

    /// Today's plans not yet done and calendar events not yet over, in time order.
    private func upcoming(data: StudyData, now: Date, running: String?) -> [WidgetSnapshot.Upcoming] {
        let today = Clock.key(now)
        var out: [WidgetSnapshot.Upcoming] = data.plans.filter { $0.day == today && !$0.done && $0.id != running }.map { p in
            let sub = data.subject(p.subject)
            let time = p.startTime.flatMap { t -> Date? in
                let parts = t.split(separator: ":").compactMap { Int($0) }
                return parts.count == 2 ? Calendar.current.date(bySettingHour: parts[0], minute: parts[1], second: 0, of: now) : nil
            }
            let detail = [sub?.name, hm(Double(p.estimate)), p.target > 0 ? "\(p.progress)/\(p.target)" : nil].compactMap { $0 }.joined(separator: " · ")
            return WidgetSnapshot.Upcoming(time: time, title: p.title, color: sub?.color ?? "#6366f1", event: false, detail: detail, planId: p.id)
        }
        out += events.filter { !$0.allDay && Calendar.current.isDate($0.start, inSameDayAs: now) && $0.end > now }.map {
            WidgetSnapshot.Upcoming(time: $0.start, title: $0.title, color: $0.color ?? "#f472b6", event: true, detail: "일정", planId: nil)
        }
        return Array(out.sorted { ($0.time ?? .distantFuture) < ($1.time ?? .distantFuture) }.prefix(8))
    }
    /// The day's painted cells, merged into runs of one subject.
    private func runs(model: AppModel, nowMs: Int64, day: String) -> [WidgetSnapshot.Run] {
        let cells = Core.shared.dayCells(data: model.live(nowMs), day: day)
        let colors = Dictionary(uniqueKeysWithValues: model.data.subjects.map { ($0.id, $0.color) })
        var out: [WidgetSnapshot.Run] = []
        for i in 0..<288 {
            guard let sub = cells[i]?.subject, let c = colors[sub] else { continue }
            if let last = out.last, last.to == i, last.color == c { out[out.count - 1].to = i + 1 } else { out.append(WidgetSnapshot.Run(from: i, to: i + 1, color: c)) }
        }
        return out
    }
}
