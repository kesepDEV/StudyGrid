import Foundation
import ActivityKit

/// One Lock Screen Live Activity for the day: the focus timer while focusing, today's plan otherwise.
/// Dates let the system tick the timers and plan progress without the app running.
struct FocusAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var focusing: Bool
        var subject: String
        var color: String
        var plan: String?
        /// now − start = elapsed focus (while not paused)
        var start: Date
        var paused: Bool
        var pausedElapsed: Double
        /// The plan's estimate as a time span, so progress and time left move by themselves.
        var planStart: Date?
        var planEnd: Date?
        var progress: Int
        var target: Int
        var todayMinutes: Int
        var goalMinutes: Int
        var nextPlan: String?
        var nextPlanTime: String?
        var nextEvent: String?
        var nextEventTime: String?
        var plansDone: Int
        var plansTotal: Int
    }
    var id: String
}

/// What the Home Screen widget shows, written by the app into the shared app group.
struct WidgetSnapshot: Codable {
    struct Item: Codable { var name: String; var color: String; var minutes: Int }
    var day: String
    var todayMinutes: Int
    var goalMinutes: Int
    var subjects: [Item]
    var running: Item?
    var runningStart: Date?
    var runningPaused: Bool
    var updated: Date

    static let base = "group.app.studygrid.ipad"
    /// SideStore and AltStore re-sign with the team ID appended to bundle and app-group IDs
    /// (app.studygrid.ipad.AP456ZVMN8 → group.app.studygrid.ipad.AP456ZVMN8), so find the group that exists.
    static let group: String = {
        let bundle = Bundle.main.bundleIdentifier ?? ""
        var candidates: [String] = []
        for root in ["app.studygrid.ipad.widgets", "app.studygrid.ipad"] where bundle.hasPrefix(root) {
            let suffix = String(bundle.dropFirst(root.count))
            if !suffix.isEmpty { candidates.append(base + suffix) }
            break
        }
        candidates.append(base)
        return candidates.first { FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: $0) != nil } ?? base
    }()
    /// Whether the app and the widget can see each other's data on this install.
    static var shared: Bool { FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group) != nil }
    static func load() -> WidgetSnapshot? {
        UserDefaults(suiteName: group)?.data(forKey: "snapshot").flatMap { try? JSONDecoder().decode(WidgetSnapshot.self, from: $0) }
    }
    func save() { UserDefaults(suiteName: Self.group)?.set(try? JSONEncoder().encode(self), forKey: "snapshot") }
}
