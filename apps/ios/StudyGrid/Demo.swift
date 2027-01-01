import Foundation

/// Sample data for `-demo` launches (CI screenshots); never saved.
enum Demo {
    private static func at(_ h: Int, _ m: Int, day: Int = 0) -> Int64 {
        let d = Calendar.current.date(bySettingHour: h, minute: m, second: 0, of: Calendar.current.date(byAdding: .day, value: day, to: Date())!)!
        return Int64(d.timeIntervalSince1970 * 1000)
    }
    static var data: StudyData {
        var d = StudyData.defaults
        d.json["subjects"] = [["id": "math", "name": "수학", "color": "#6366f1"], ["id": "english", "name": "영어", "color": "#0d9488"],
                              ["id": "korean", "name": "국어", "color": "#db7c30"], ["id": "physics", "name": "물리", "color": "#3b82f6"]]
        d.json["goals"] = ["math": 180, "english": 90, "korean": 120, "physics": 60]
        var sessions: [JSON] = []
        func add(_ id: String, _ s: String, _ from: Int64, _ minutes: Int64, plan: String? = nil) {
            sessions.append(["id": .string(id), "subject": .string(s), "plan": .str(plan), "spans": [[.num(from), .num(minutes * 60000)]]])
        }
        add("d1", "math", at(8, 40), 70, plan: "p1"); add("d2", "english", at(10, 5), 45); add("d3", "physics", at(11, 0), 35)
        for back in 1...6 { add("w\(back)a", ["math", "english", "korean"][back % 3], at(9, 0, day: -back), Int64(60 + back * 17)); add("w\(back)b", "physics", at(14, 0, day: -back), Int64(30 + back * 9)) }
        d.json["sessions"] = .array(sessions)
        let today = Clock.key()
        d.json["manualRecords"] = .array((0..<6).map { ["day": .string(today), "slot": .num(13 * 12 + $0), "subject": "korean", "updatedAt": .num(at(13, 40))] })
        d.json["plans"] = [
            ["id": "p1", "title": "수능특강 수학II 3단원", "subject": "math", "day": .string(today), "estimate": 90, "actualSeconds": 0, "done": false, "progress": 12, "target": 30, "startTime": "08:40"],
            ["id": "p2", "title": "EBS 영어 독해 2강", "subject": "english", "day": .string(today), "estimate": 45, "actualSeconds": 0, "done": true, "progress": 0, "target": 0, "startTime": "10:00"],
            ["id": "p3", "title": "비문학 3지문", "subject": "korean", "day": .string(today), "estimate": 60, "actualSeconds": 0, "done": false, "progress": 0, "target": 3, "startTime": "19:00"],
            ["id": "p4", "title": "물리 역학 문제집", "subject": "physics", "day": .string(Clock.add(today, days: 1)), "estimate": 50, "actualSeconds": 0, "done": false, "progress": 0, "target": 20, "startTime": "09:00"],
        ]
        return d
    }
    static var events: [CalEvent] {
        func at(_ h: Int, _ m: Int) -> Date { Calendar.current.date(bySettingHour: h, minute: m, second: 0, of: Date())! }
        return [CalEvent(id: "e1", title: "영어 학원", start: at(17, 0), end: at(19, 0), allDay: false, color: "#3b82f6"),
                CalEvent(id: "e2", title: "가족 저녁", start: at(19, 30), end: at(20, 30), allDay: false, color: "#9ca3af"),
                CalEvent(id: "e3", title: "/sg수학 쎈 B단계 3단원", start: at(14, 0), end: at(15, 40), allDay: false, color: "#6366f1")]
    }
    static var running: Running? {
        let start = Clock.now - (ProcessInfo.processInfo.arguments.contains("-long") ? 5 * 60 : 72) * 60000 - 37000
        return Running(id: "demo-run", subject: "math", planId: "p1", origin: start, since: start, parts: [])
    }
}
