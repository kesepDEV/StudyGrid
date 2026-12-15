import Foundation
import ActivityKit
import AppIntents

/// Buttons on the Lock Screen Live Activity. LiveActivityIntent runs in the app's process
/// (launched in the background if needed), where StudyGridApp installs these handlers.
@MainActor enum FocusControl {
    static var stop: (@MainActor () async -> Void)?
    static var togglePause: (@MainActor () async -> Void)?
}
struct StopFocusIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "공부 종료"
    init() {}
    @MainActor func perform() async throws -> some IntentResult { await FocusControl.stop?(); return .result() }
}
struct PauseFocusIntent: LiveActivityIntent {
    static var title: LocalizedStringResource = "일시정지 / 다시 시작"
    init() {}
    @MainActor func perform() async throws -> some IntentResult { await FocusControl.togglePause?(); return .result() }
}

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
    struct Item: Codable { var name: String; var color: String; var minutes: Int; var goal: Int? = nil }
    /// A plan or calendar event still ahead today.
    struct Upcoming: Codable { var time: Date?; var title: String; var color: String; var event: Bool; var detail: String; var planId: String? }
    /// A run of five-minute cells painted with one subject (0..<288).
    struct Run: Codable { var from: Int; var to: Int; var color: String }
    var day: String
    var todayMinutes: Int
    var goalMinutes: Int
    var subjects: [Item]
    var running: Item?
    var runningStart: Date?
    var runningPaused: Bool
    var updated: Date
    var plan: String? = nil
    var planStart: Date? = nil
    var planEnd: Date? = nil
    var progress: Int? = nil
    var target: Int? = nil
    var upcoming: [Upcoming]? = nil
    var runs: [Run]? = nil
    var greeting: String? = nil
    var greetingSub: String? = nil

    static let base = "group.app.studygrid.ipad"
    /// SideStore and AltStore re-sign with the team ID appended to bundle and app-group IDs
    /// (app.studygrid.ipad.AP456ZVMN8 → group.app.studygrid.ipad.AP456ZVMN8), so find the group that exists.
    /// The widget extension is re-signed as app.studygrid.ipad.<TEAM>.widgets, so the suffix can't be
    /// read off the bundle ID by prefix. Trust the provisioning profile first, then try every
    /// team-ID-looking piece of the bundle ID.
    static let group: String = {
        var candidates = provisionedGroups().filter { $0.hasPrefix(base) }
        let bundle = Bundle.main.bundleIdentifier ?? ""
        for part in bundle.split(separator: ".") where part.count == 10 && part.allSatisfy({ $0.isUppercase || $0.isNumber }) {
            candidates.append(base + "." + part)
        }
        if let team = provisionedTeam() { candidates.append(base + "." + team) }
        candidates.append(base)
        return candidates.first { FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: $0) != nil }
            ?? candidates.first ?? base
    }()
    private static let profile: [String: Any]? = {
        guard let url = Bundle.main.url(forResource: "embedded", withExtension: "mobileprovision"),
              let data = try? Data(contentsOf: url),
              let start = data.range(of: Data("<?xml".utf8)),
              let end = data.range(of: Data("</plist>".utf8), in: start.lowerBound..<data.endIndex) else { return nil }
        return (try? PropertyListSerialization.propertyList(from: data[start.lowerBound..<end.upperBound], format: nil)) as? [String: Any]
    }()
    static func provisionedGroups() -> [String] {
        (profile?["Entitlements"] as? [String: Any])?["com.apple.security.application-groups"] as? [String] ?? []
    }
    static func provisionedTeam() -> String? { (profile?["TeamIdentifier"] as? [String])?.first }
    /// Whether the app and the widget can see each other's data on this install.
    static var shared: Bool { FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group) != nil }
    static func load() -> WidgetSnapshot? {
        UserDefaults(suiteName: group)?.data(forKey: "snapshot").flatMap { try? JSONDecoder().decode(WidgetSnapshot.self, from: $0) }
    }
    func save() { UserDefaults(suiteName: Self.group)?.set(try? JSONEncoder().encode(self), forKey: "snapshot") }
}
