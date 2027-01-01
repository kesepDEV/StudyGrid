import SwiftUI

/// Which device is focusing, shared as kind "workbook" rows of studygrid_changes (apps/web/lib/presence.ts).
struct Presence: Equatable { var state: String, key: String, subject: String?, start: Int64?, device: String }

@MainActor final class AppModel: ObservableObject {
    @Published var data: StudyData { didSet { if data != oldValue { save(); refreshGlance() } } }
    @Published var running: Running? { didSet { if running != oldValue { saveRunning(); wake = true; refreshGlance(); if !demo { LongRun.schedule(running) } } } }
    @Published private(set) var account: AuthSession?
    @Published var status = "기기에 저장"
    @Published var remote: Presence?
    @Published var message: String?
    @Published var selected: String?
    @Published var ending: Ending?
    /// Newest change id, and when everything was last read, after a complete sync of this account.
    private var seen: (owner: String, head: String, at: Date)?
    let demo: Bool
    let auth: Auth
    private var glanceTask: Task<Void, Never>?
    private var lastGlance = Date.distantPast
    var active = true { didSet { if active { wake = true } else { flushSave(wait: true) } } }
    private var wake = false
    private var syncing = false
    private var loop: Task<Void, Never>?
    /// The one model of this process, so a Live Activity button handled in the background acts on it.
    private(set) static weak var current: AppModel?
    static func shared() -> AppModel { current ?? AppModel() }
    let device: String = {
        if let d = UserDefaults.standard.string(forKey: "device") { return d }
        let d = UUID().uuidString.lowercased(); UserDefaults.standard.set(d, forKey: "device"); return d
    }()

    init(demo: Bool = ProcessInfo.processInfo.arguments.contains("-demo")) {
        let a = Auth()
        self.demo = demo
        auth = a
        account = demo ? nil : a.session
        let d = demo ? Demo.data : AppModel.read(owner: a.session?.userId)
        data = d
        running = demo ? (ProcessInfo.processInfo.arguments.contains("-idle") ? nil : Demo.running) : AppModel.readRunning(owner: a.session?.userId)
        selected = d.courses.first?.id
        if !demo { loop = Task { [weak self] in await self?.run() } }
        AppModel.current = self
        refreshGlance()
    }

    var owner: String? { account?.userId }

    /// The data with the running timer counted in, for totals and the grid while focusing.
    func live(_ now: Int64 = Clock.now) -> StudyData {
        guard let r = running else { return data }
        var d = data; d.addSession(r, end: now); return d
    }

    // MARK: Focus

    func start(_ subject: String, plan: String? = nil) {
        if running != nil { finish() }
        let now = Clock.now
        running = Running(id: UUID().uuidString.lowercased(), subject: subject, planId: plan, origin: now, since: now, parts: [])
        selected = subject
    }
    func pause() {
        guard var r = running, let s = r.since else { return }
        let now = Clock.now; r.parts.append([s, now - s]); r.since = nil; running = r
    }
    func resume() { guard var r = running, r.since == nil else { return }; r.since = Clock.now; running = r }
    func finish(at end: Int64 = Clock.now) {
        guard let r = running else { return }
        data.addSession(r, end: end); running = nil; ending = nil
    }
    var forgotten: Bool { running?.since.map { Clock.now - $0 >= LongRun.limit } ?? false }
    func askEnd(ambient: Bool = false) { if let r = running { ending = Ending(run: r, at: Clock.now, ambient: ambient) } }
    /// Ending by hand: a timer left running for hours asks when the studying really stopped.
    func stop(ambient: Bool = false) { if forgotten { askEnd(ambient: ambient) } else { finish() } }
    /// "아직 공부 중": closes the long stretch and opens a new one, so the question comes back only after another long run.
    func stillHere() {
        guard var r = running, let s = r.since else { return }
        let now = Clock.now; r.parts.append([s, now - s]); r.since = now; running = r
    }

    /// From the Lock Screen: apply at once, save, and update the Live Activity before the system
    /// suspends the app again.
    func fromLockScreen(_ change: () -> Void) async {
        change()
        flushSave(wait: true)
        glanceTask?.cancel()
        Glance.shared.update(model: self)
        try? await Task.sleep(nanoseconds: 700_000_000)
    }

    /// Lock Screen Live Activity and Home Screen widget, a moment after the last change.
    func refreshGlance() {
        glanceTask?.cancel()
        glanceTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 300_000_000)
            guard let self, !Task.isCancelled else { return }
            self.lastGlance = Date(); Glance.shared.update(model: self)
        }
    }

    func paint(day: String, slots: [Int], subject: String?) { guard !slots.isEmpty else { return }; data.paint(day: day, slots: slots, subject: subject) }

    // MARK: Account

    func signIn() {
        Task {
            do {
                let s = try await auth.signIn()
                switchOwner(to: s)
            } catch AuthError.cancelled {
            } catch { message = error.localizedDescription }
        }
    }
    func signOut() {
        if running != nil { message = "집중을 종료한 뒤 로그아웃해 주세요."; return }
        auth.signOut(); account = nil; data = AppModel.read(owner: nil); running = AppModel.readRunning(owner: nil); status = "기기에 저장"
    }
    private func switchOwner(to s: AuthSession) {
        if let r = running { var d = data; d.addSession(r); data = d; running = nil }
        account = s
        data = AppModel.read(owner: s.userId)
        running = AppModel.readRunning(owner: s.userId)
        selected = data.courses.first?.id
        status = "동기화 중"; wake = true
    }

    // MARK: Storage (Application Support/StudyGrid, one file per account; "guest" before signing in)

    private static var folder: URL {
        let u = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("StudyGrid", isDirectory: true)
        try? FileManager.default.createDirectory(at: u, withIntermediateDirectories: true)
        return u
    }
    private static func file(_ name: String) -> URL { folder.appendingPathComponent(name + ".json") }
    static func read(owner: String?) -> StudyData {
        disk.sync {}  // let queued writes land first, so switching accounts never reads a stale file
        if let d = try? Data(contentsOf: file(owner ?? "guest")), let j = JSON.parse(d), case .object = j { return StudyData(json: j) }
        // A signed-in account starts empty so this device never pushes default subjects into it.
        return owner == nil ? .defaults : .empty
    }
    /// Writes happen in order on one background queue, so encoding and disk I/O stay off the main thread.
    private static let disk = DispatchQueue(label: "app.studygrid.save", qos: .utility)
    private var pending: (file: URL, data: StudyData)?
    private var saveTask: Task<Void, Never>?

    /// Saves a moment after the last change instead of on every one, so painting across the grid
    /// does not encode and rewrite the whole file per cell. Leaving the app flushes at once.
    private func save() {
        guard !demo else { return }
        let file = AppModel.file(owner ?? "guest")
        if let p = pending, p.file != file { flushSave() }  // another account's last change goes to its own file first
        pending = (file, data)
        saveTask?.cancel()
        saveTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 400_000_000)
            guard !Task.isCancelled else { return }
            self?.flushSave()
        }
    }
    func flushSave(wait: Bool = false) {
        saveTask?.cancel(); saveTask = nil
        if let p = pending {
            pending = nil
            AppModel.disk.async { try? Data(p.data.json.text.utf8).write(to: p.file, options: .atomic) }
        }
        if wait { AppModel.disk.sync {} }
    }
    private static func readRunning(owner: String?) -> Running? {
        UserDefaults.standard.data(forKey: "running-" + (owner ?? "guest")).flatMap { try? JSONDecoder().decode(Running.self, from: $0) }
    }
    private func saveRunning() {
        guard !demo else { return }
        UserDefaults.standard.set(running.flatMap { try? JSONEncoder().encode($0) }, forKey: "running-" + (owner ?? "guest"))
    }
    private func journal(_ owner: String) -> JSON { (try? Data(contentsOf: AppModel.file("journal-" + owner))).flatMap { JSON.parse($0) } ?? [:] }
    private func setJournal(_ owner: String, _ j: JSON) { try? Data(j.text.utf8).write(to: AppModel.file("journal-" + owner), options: .atomic) }

    // MARK: Sync (same protocol as apps/web/lib/sync.ts)

    private func run() async {
        while !Task.isCancelled {
            if active { await cycle() }
            if Date().timeIntervalSince(lastGlance) > 300 { refreshGlance() }
            for _ in 0..<16 { if wake { break }; try? await Task.sleep(nanoseconds: 500_000_000) }
            wake = false
        }
    }
    func syncNow() { wake = true }

    private func request(_ query: String, token: String, body: JSON? = nil, prefer: String? = nil) async throws -> JSON {
        var r = URLRequest(url: URL(string: Config.supabase.absoluteString + "/rest/v1/studygrid_changes?" + query)!)
        r.setValue(Config.key, forHTTPHeaderField: "apikey"); r.setValue("Bearer " + token, forHTTPHeaderField: "Authorization")
        r.setValue("application/json", forHTTPHeaderField: "Content-Type"); r.cachePolicy = .reloadIgnoringLocalCacheData
        if let body { r.httpMethod = "POST"; r.httpBody = Data(body.text.utf8); r.setValue(prefer ?? "resolution=ignore-duplicates,return=minimal", forHTTPHeaderField: "Prefer") }
        let (d, resp) = try await URLSession.shared.data(for: r)
        let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(code) else { throw AuthError.failed("Supabase \(code)") }
        return body == nil ? (JSON.parse(d) ?? []) : []
    }

    private func cycle() async {
        guard let owner, !syncing else { return }
        syncing = true; defer { syncing = false }
        guard let token = await auth.access() else {
            if auth.session == nil { account = nil; status = "다시 로그인해 주세요" } else { status = "오프라인 · 재연결 대기" }
            return
        }
        do {
            try await presence(owner: owner, token: token)
            if running != nil { status = "집중 중 · 종료 후 동기화"; return }
            let snapshot = data.json
            let collected = Core.shared.collect(data: snapshot, journal: journal(owner))
            setJournal(owner, collected)
            let pending = collected["pending"].array
            for i in stride(from: 0, to: pending.count, by: 100) {
                _ = try await request("on_conflict=user_id,change_id", token: token, body: .array(Array(pending[i..<min(i + 100, pending.count)])))
            }
            // Most cycles find nothing new: ask for the newest change only, and read the whole history when it moved
            // (or every ten minutes, in case two devices' writes landed out of order).
            let head = try await request("select=change_id&order=received_at.desc&limit=1&user_id=eq." + owner, token: token).array.first?["change_id"].string ?? ""
            if pending.isEmpty, let s = seen, s.owner == owner, s.head == head, Date().timeIntervalSince(s.at) < 600 { status = "동기화됨"; return }
            var events: [JSON] = []
            while true {
                let after = events.last?["change_id"].string.map { "&change_id=gt." + $0 } ?? ""
                let page = try await request("select=*&order=change_id&limit=500&user_id=eq." + owner + after, token: token).array
                events += page
                if page.count < 500 { break }
            }
            guard self.owner == owner, data.json == snapshot, running == nil else { return }
            let merged = Core.shared.reconcile(data: snapshot, events: .array(events))
            if !Core.shared.same(collected["base"], merged.journal["base"]) { data = StudyData(json: merged.data) }
            setJournal(owner, merged.journal)
            seen = (owner, head, Date())
            if selected == nil || data.subject(selected)?.archived != false { selected = data.courses.first?.id }
            status = "동기화됨"
        } catch let e as URLError where e.code == .notConnectedToInternet || e.code == .networkConnectionLost || e.code == .timedOut {
            status = "오프라인 · 재연결 대기"
        } catch {
            status = "동기화 오류 · " + error.localizedDescription
        }
    }

    private func presence(owner: String, token: String) async throws {
        let rows = try await request("select=payload&user_id=eq.\(owner)&kind=eq.workbook&entity_id=eq.focus-presence&order=modified_at.desc&limit=1", token: token).array
        let p = rows.first.map { r -> Presence in
            let j = r["payload"]; return Presence(state: j["state"].string ?? "", key: j["key"].string ?? "", subject: j["subject"].string, start: j["start"].int64, device: j["device"].string ?? "")
        }
        let otherRunning = p?.state == "running" && p?.device != device
        if let r = running {
            let key = device + ":" + r.id
            if otherRunning, let p, (p.start ?? 0) >= r.origin {
                finish(at: p.start ?? Clock.now); remote = p; message = "다른 기기에서 집중을 시작해 이 기기의 집중을 종료했어요."; return
            }
            if otherRunning || p?.key != key || p?.state != "running" {
                try await announce(token: token, ["state": "running", "key": .string(key), "subject": .string(r.subject), "plan": .str(r.planId), "start": .num(r.origin)])
            }
            remote = nil
        } else if otherRunning {
            remote = p
        } else {
            remote = nil
            if let p, p.state == "running" { try await announce(token: token, ["state": "idle", "key": .string(p.key)]) }
        }
    }
    private func announce(token: String, _ payload: JSON) async throws {
        var p = payload; p["device"] = .string(device); p["at"] = .num(Clock.now)
        let row: JSON = ["change_id": .string(UUID().uuidString.lowercased()), "kind": "workbook", "entity_id": "focus-presence", "parent_ids": [],
                         "modified_at": .string(ISO8601DateFormatter().string(from: Date())), "deleted": false, "payload": p]
        _ = try await request("on_conflict=user_id,change_id", token: token, body: [row], prefer: "return=minimal")
    }
}
