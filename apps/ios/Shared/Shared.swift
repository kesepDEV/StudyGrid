import Foundation
import ActivityKit

/// The focus timer on the Lock Screen. `start` is set so that `now - start` is the elapsed time,
/// which lets the system tick the timer without the app running.
struct FocusAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        var subject: String
        var color: String
        var plan: String?
        var start: Date
        var paused: Bool
        var pausedElapsed: Double
        var todayMinutes: Int
        var goalMinutes: Int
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

    static let group = "group.app.studygrid.ipad"
    static func load() -> WidgetSnapshot? {
        UserDefaults(suiteName: group)?.data(forKey: "snapshot").flatMap { try? JSONDecoder().decode(WidgetSnapshot.self, from: $0) }
    }
    func save() { UserDefaults(suiteName: Self.group)?.set(try? JSONEncoder().encode(self), forKey: "snapshot") }
}
