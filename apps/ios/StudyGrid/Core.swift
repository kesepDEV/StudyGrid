import Foundation
import JavaScriptCore

/// Runs core.js (shared/sync.js and the web app's data logic, bundled by scripts/build-core.sh).
/// All calls happen on the main thread; inputs and outputs are JSON text.
final class Core {
    static let shared = Core()
    private let context: JSContext
    private let sg: JSValue

    private init() {
        context = JSContext()!
        context.exceptionHandler = { _, error in print("core.js:", error?.toString() ?? "?") }
        let uuid: @convention(block) () -> String = { UUID().uuidString.lowercased() }
        context.setObject(uuid, forKeyedSubscript: "nativeUUID" as NSString)
        let url = Bundle.main.url(forResource: "core", withExtension: "js")!
        context.evaluateScript(try! String(contentsOf: url, encoding: .utf8))
        sg = context.objectForKeyedSubscript("SG")
    }

    private func call(_ name: String, _ args: [String]) -> String {
        sg.invokeMethod(name, withArguments: args)?.toString() ?? "null"
    }

    /// Recent answers of the pure view functions (dayCells, totals, perDay). Screens redraw every
    /// second or minute with mostly the same input (the Ambient clock above all), so an unchanged
    /// input skips the round trip through JavaScriptCore. collect/reconcile are never cached.
    private var recent: [(key: [String], value: String)] = []
    private func view(_ name: String, _ args: [String]) -> String {
        let key = [name] + args
        if let hit = recent.firstIndex(where: { $0.key == key }) { return recent[hit].value }
        let value = call(name, args)
        recent.insert((key, value), at: 0)
        if recent.count > 12 { recent.removeLast() }
        return value
    }

    func collect(data: JSON, journal: JSON) -> JSON { JSON.parse(call("collect", [data.text, journal.text])) ?? journal }
    func reconcile(data: JSON, events: JSON) -> (data: JSON, journal: JSON) {
        let r = JSON.parse(call("reconcile", [data.text, events.text])) ?? .null
        return (r["data"], r["journal"])
    }
    func same(_ a: JSON, _ b: JSON) -> Bool { call("same", [a.text, b.text]) == "true" }

    /// slot → (dominant subject or nil for an erased cell, portions in ms)
    func dayCells(data: StudyData, day: String) -> [Int: (subject: String?, portions: [String: Double])] { dayCells(data: data.json, day: day) }
    func totals(data: StudyData, from: String, to: String) -> [String: Double] { totals(data: data.json, from: from, to: to) }
    func perDay(data: StudyData, days: [String]) -> [Double] { perDay(data: data.json, days: days) }
    func dayCells(data: JSON, day: String) -> [Int: (subject: String?, portions: [String: Double])] {
        var out: [Int: (String?, [String: Double])] = [:]
        for row in (JSON.parse(view("dayCells", [data.text, day])) ?? .null).array {
            let r = row.array
            guard r.count == 3, let slot = r[0].int else { continue }
            out[slot] = (r[1].string, r[2].object.compactMapValues(\.double))
        }
        return out
    }
    /// Minutes per subject from `from` to `to` (inclusive); `running` adds the live session for today.
    func totals(data: JSON, from: String, to: String, running: JSON = .null) -> [String: Double] {
        // With a running session the script reads the clock itself, so that case is never cached.
        let args = [data.text, from, to, running.text]
        return (JSON.parse(running == .null ? view("totals", args) : call("totals", args)) ?? .null).object.compactMapValues(\.double)
    }
    func perDay(data: JSON, days: [String]) -> [Double] {
        (JSON.parse(view("perDay", [data.text, JSON.array(days.map { .string($0) }).text])) ?? .null).array.compactMap(\.double)
    }
}
