import SwiftUI

struct Subject: Identifiable, Hashable {
    var id: String, name: String, color: String, archived: Bool
    init(_ j: JSON) { id = j["id"].string ?? ""; name = j["name"].string ?? ""; color = j["color"].string ?? "#888888"; archived = j["archived"].bool ?? false }
    var tint: Color { Color(hex: color) }
}

struct Plan: Identifiable, Hashable {
    var id: String, title: String, subject: String, day: String
    var estimate: Int, actualSeconds: Double, done: Bool, progress: Int, target: Int
    var startTime: String?, carriedFrom: String?
    init(_ j: JSON) {
        id = j["id"].string ?? UUID().uuidString.lowercased(); title = j["title"].string ?? ""; subject = j["subject"].string ?? ""
        day = j["day"].string ?? ""; estimate = j["estimate"].int ?? 30; actualSeconds = j["actualSeconds"].double ?? 0
        done = j["done"].bool ?? false; progress = j["progress"].int ?? 0; target = j["target"].int ?? 0
        startTime = j["startTime"].string.flatMap { $0.isEmpty ? nil : $0 }; carriedFrom = j["carriedFrom"].string
    }
}

struct Session: Identifiable {
    var id: String, subject: String, plan: String?, spans: [(start: Int64, ms: Int64)]
    init(_ j: JSON) {
        id = j["id"].string ?? ""; subject = j["subject"].string ?? ""; plan = j["plan"].string
        spans = j["spans"].array.compactMap { s -> (start: Int64, ms: Int64)? in let a = s.array; guard a.count == 2, let st = a[0].int64, let ms = a[1].int64 else { return nil }; return (st, ms) }
    }
    var total: Int64 { spans.reduce(0) { $0 + $1.ms } }
}

/// A focus timer in progress. `parts` are finished stretches; `since` is set while it is ticking.
struct Running: Codable, Equatable {
    var id: String
    var subject: String
    var planId: String?
    var origin: Int64
    var since: Int64?
    var parts: [[Int64]]
    var paused: Bool { since == nil }
    func elapsed(_ now: Int64 = Clock.now) -> Int64 { parts.reduce(0) { $0 + $1[1] } + (since.map { max(0, now - $0) } ?? 0) }
    /// What the web's withRunning() needs: the current stretch only (finished parts are not yet in the data).
    var live: JSON { since.map { ["start": .num($0), "subject": .string(subject)] } ?? .null }
}

enum Clock {
    static var now: Int64 { Int64(Date().timeIntervalSince1970 * 1000) }
    static let dayFormat: DateFormatter = { let f = DateFormatter(); f.calendar = Calendar(identifier: .gregorian); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyy-MM-dd"; return f }()
    static func key(_ date: Date = Date()) -> String { dayFormat.string(from: date) }
    static let timeFormat: DateFormatter = { let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "HH:mm"; return f }()
    static func hhmm(_ date: Date) -> String { timeFormat.string(from: date) }
    static func date(_ key: String) -> Date { dayFormat.date(from: key) ?? Date() }
    static func add(_ key: String, days: Int) -> String { self.key(Calendar.current.date(byAdding: .day, value: days, to: date(key))!) }
    static func monday(of key: String) -> String { let d = date(key); let wd = (Calendar.current.component(.weekday, from: d) + 5) % 7; return add(key, days: -wd) }
    static func label(_ key: String, weekday: Bool = true) -> String {
        let f = DateFormatter(); f.locale = Locale(identifier: "ko_KR"); f.dateFormat = weekday ? "M월 d일 EEEE" : "M월 d일"; return f.string(from: date(key))
    }
}

/// "1시간 30분", "45분": minutes written out so 1:30 is never read as a minute and a half.
func hm(_ minutes: Double) -> String {
    let m = Int(minutes.rounded(.down)); return m >= 60 ? (m % 60 == 0 ? "\(m / 60)시간" : "\(m / 60)시간 \(m % 60)분") : "\(m)분"
}
func stopwatch(_ ms: Int64) -> String {
    let s = ms / 1000; return s >= 3600 ? String(format: "%d:%02d:%02d", s / 3600, s % 3600 / 60, s % 60) : String(format: "%02d:%02d", s / 60, s % 60)
}

extension Color {
    init(hex: String) {
        var v: UInt64 = 0; Scanner(string: hex.trimmingCharacters(in: CharacterSet(charactersIn: "#"))).scanHexInt64(&v)
        self.init(.sRGB, red: Double((v >> 16) & 255) / 255, green: Double((v >> 8) & 255) / 255, blue: Double(v & 255) / 255)
    }
}

/// The document the web app calls Data (shared/backup.d.ts), held as JSON with typed accessors.
struct StudyData: Equatable {
    var json: JSON
    static let empty = StudyData(json: ["subjects": [], "plans": [], "goals": [:], "sessions": [], "manualRecords": [], "calendarLinks": [], "settings": [:]])
    static let defaults: StudyData = {
        var d = empty
        d.json["subjects"] = [["id": "math", "name": "수학", "color": "#6366f1"], ["id": "english", "name": "영어", "color": "#0d9488"], ["id": "korean", "name": "국어", "color": "#db7c30"]]
        return d
    }()

    var subjects: [Subject] { json["subjects"].array.map(Subject.init) }
    var courses: [Subject] { subjects.filter { !$0.archived } }
    var plans: [Plan] { json["plans"].array.map(Plan.init) }
    var sessions: [Session] { json["sessions"].array.map(Session.init) }
    var goals: [String: Int] { json["goals"].object.compactMapValues(\.int) }
    func subject(_ id: String?) -> Subject? { subjects.first { $0.id == id } }

    mutating func paint(day: String, slots: [Int], subject: String?) {
        let now = Clock.now
        var records = json["manualRecords"].array.filter { r in !(r["day"].string == day && slots.contains(r["slot"].int ?? -1)) }
        for slot in slots { records.append(["day": .string(day), "slot": .num(slot), "subject": .str(subject), "updatedAt": .num(now)]) }
        json["manualRecords"] = .array(records)
    }
    mutating func addSession(_ r: Running, end: Int64 = Clock.now) {
        var parts = r.parts
        if let s = r.since { parts.append([s, end - s]) }
        parts = parts.map { [$0[0], min($0[1], end - $0[0])] }.filter { $0[1] > 0 }
        guard !parts.isEmpty else { return }
        var list = json["sessions"].array
        list.append(["id": .string(r.id), "subject": .string(r.subject), "plan": .str(r.planId), "spans": .array(parts.map { [.num($0[0]), .num($0[1])] })])
        json["sessions"] = .array(list)
    }
    /// Deletes a session and the erasures made over it afterwards, so other sessions in that time show again.
    mutating func removeSession(_ id: String) {
        guard let target = sessions.first(where: { $0.id == id }) else { return }
        var cleared: [String: Int64] = [:]  // "day:slot" → when the span over it began
        for span in target.spans {
            var t = span.start - span.start % 300_000
            while t < span.start + span.ms {
                let d = Date(timeIntervalSince1970: Double(t) / 1000), c = Calendar.current.dateComponents([.hour, .minute], from: d)
                cleared["\(Clock.key(d)):\(c.hour! * 12 + c.minute! / 5)"] = span.start
                t += 300_000
            }
        }
        json["manualRecords"] = .array(json["manualRecords"].array.filter { r in
            guard r["subject"].string == nil, let from = cleared["\(r["day"].string ?? ""):\(r["slot"].int ?? -1)"] else { return true }
            return (r["updatedAt"].int64 ?? 0) < from
        })
        json["sessions"] = .array(json["sessions"].array.filter { $0["id"].string != id })
    }
    /// Moves the end of a saved session earlier.
    mutating func trimSession(_ id: String, end: Int64) {
        var list = json["sessions"].array
        guard let i = list.firstIndex(where: { $0["id"].string == id }) else { return }
        let spans = Session(list[i]).spans.filter { $0.start < end }.map { (start: $0.start, ms: min($0.ms, end - $0.start)) }
        guard !spans.isEmpty else { return }
        list[i]["spans"] = .array(spans.map { [.num($0.start), .num($0.ms)] })
        json["sessions"] = .array(list)
    }

    mutating func upsertSubject(id: String?, name: String, color: String, archived: Bool = false) {
        var list = json["subjects"].array
        if let id, let i = list.firstIndex(where: { $0["id"].string == id }) {
            list[i]["name"] = .string(name); list[i]["color"] = .string(color); list[i]["archived"] = .bool(archived)
        } else {
            list.append(["id": .string(UUID().uuidString.lowercased()), "name": .string(name), "color": .string(color)])
        }
        json["subjects"] = .array(list)
    }
    mutating func setGoal(_ id: String, _ minutes: Int) { var g = json["goals"]; g[id] = .num(minutes); json["goals"] = g }

    mutating func savePlan(_ p: Plan) {
        var list = json["plans"].array
        var j: JSON = list.first { $0["id"].string == p.id } ?? [:]
        j["id"] = .string(p.id); j["title"] = .string(p.title); j["subject"] = .string(p.subject); j["day"] = .string(p.day)
        j["estimate"] = .num(p.estimate); j["actualSeconds"] = .number(p.actualSeconds); j["done"] = .bool(p.done)
        j["progress"] = .num(p.progress); j["target"] = .num(p.target); j["startTime"] = .string(p.startTime ?? "")
        if let c = p.carriedFrom { j["carriedFrom"] = .string(c) }
        if let i = list.firstIndex(where: { $0["id"].string == p.id }) { list[i] = j } else { list.append(j) }
        json["plans"] = .array(list)
    }
    mutating func deletePlan(_ id: String) { json["plans"] = .array(json["plans"].array.filter { $0["id"].string != id }) }
    func spent(_ plan: Plan) -> Double { plan.actualSeconds + Double(sessions.filter { $0.plan == plan.id }.reduce(0) { $0 + $1.total }) / 1000 }
}
