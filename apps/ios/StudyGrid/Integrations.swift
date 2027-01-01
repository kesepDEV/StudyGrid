import SwiftUI
import AuthenticationServices
import CryptoKit
import WebKit

// MARK: Google Calendar
// The calendar is connected once on the web (the google-calendar Edge Function keeps the refresh token);
// this app asks that function for a fresh access token and reads events directly from Google.

struct CalEvent: Identifiable, Hashable { var id: String, title: String, start: Date, end: Date, allDay: Bool, color: String? }

@MainActor final class CalendarFeed: ObservableObject {
    @Published var events: [CalEvent] = []
    @Published var status = "확인 중"
    private var token: (value: String, until: Date)?
    private var loaded = Date.distantPast
    /// /sg events of the days the plan screen shows, for its list and month grid.
    @Published var range: [CalEvent] = []
    private var rangeKey = "", rangeAt = Date.distantPast

    init() { if ProcessInfo.processInfo.arguments.contains("-demo") { events = Demo.events; status = "연결됨" } }

    func refresh(_ model: AppModel, force: Bool = false) async {
        guard force || Date().timeIntervalSince(loaded) > 300 else { return }
        guard let session = await model.auth.access() else { status = "로그인 필요"; events = []; return }
        loaded = Date()
        do {
            let access = try await googleToken(session)
            guard let access else { status = "미연결"; events = []; return }
            let from = Calendar.current.startOfDay(for: Date())
            events = try await fetch(access, from: from, to: from.addingTimeInterval(2 * 86400), max: 50); status = "연결됨"
            Glance.shared.events = events
        } catch { status = "연결 대기" }
    }

    /// The month around `day` (a week either side), kept five minutes.
    func loadMonth(of day: String, _ model: AppModel) async {
        if model.demo { range = Demo.events; return }
        let key = String(day.prefix(7))
        guard key != rangeKey || Date().timeIntervalSince(rangeAt) > 300 else { return }
        guard let session = await model.auth.access(), let access = try? await googleToken(session) else { return }
        let first = Clock.date(key + "-01")
        guard let from = Calendar.current.date(byAdding: .day, value: -7, to: first), let to = Calendar.current.date(byAdding: .day, value: 38, to: first),
              let got = try? await fetch(access, from: from, to: to, max: 2500), !Task.isCancelled else { return }
        range = got.filter { $0.title.hasPrefix("/sg") }; rangeKey = key; rangeAt = Date()
    }

    private func fetch(_ access: String, from: Date, to: Date, max: Int) async throws -> [CalEvent] {
            var cals = try await google("users/me/calendarList", access, [:])["items"].array.filter { $0["selected"].bool != false }
            if cals.isEmpty { cals = [["id": "primary"]] }
            let iso = ISO8601DateFormatter()
            var out: [CalEvent] = []
            for cal in cals.prefix(12) {
                guard let id = cal["id"].string else { continue }
                let items = try await google("calendars/" + (id.addingPercentEncoding(withAllowedCharacters: .urlPathAllowed.subtracting(CharacterSet(charactersIn: "/"))) ?? id) + "/events", access,
                                             ["timeMin": iso.string(from: from), "timeMax": iso.string(from: to), "singleEvents": "true", "orderBy": "startTime", "maxResults": String(max)])["items"].array
                for e in items where e["status"].string != "cancelled" {
                    let allDay = e["start"]["date"].string != nil
                    guard let s = parse(e["start"]), let en = parse(e["end"]) else { continue }
                    out.append(CalEvent(id: (e["id"].string ?? UUID().uuidString) + id, title: e["summary"].string ?? "(제목 없음)", start: s, end: en, allDay: allDay, color: cal["backgroundColor"].string))
                }
            }
            return out.sorted { $0.start < $1.start }
    }

    private func parse(_ j: JSON) -> Date? {
        if let d = j["dateTime"].string { return ISO8601DateFormatter().date(from: d) ?? { let f = ISO8601DateFormatter(); f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]; return f.date(from: d) }() }
        if let d = j["date"].string { return Clock.date(d) }
        return nil
    }
    private func googleToken(_ session: String) async throws -> String? {
        if let t = token, t.until > Date().addingTimeInterval(60) { return t.value }
        var r = URLRequest(url: Config.supabase.appendingPathComponent("functions/v1/google-calendar"))
        r.httpMethod = "POST"; r.httpBody = Data("{}".utf8)
        r.setValue("Bearer " + session, forHTTPHeaderField: "Authorization"); r.setValue(Config.key, forHTTPHeaderField: "apikey"); r.setValue("application/json", forHTTPHeaderField: "Content-Type")
        let (d, resp) = try await URLSession.shared.data(for: r)
        let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
        if code == 404 || code == 401 { return nil }
        guard code == 200, let j = JSON.parse(d), let a = j["access_token"].string else { throw AuthError.failed("calendar \(code)") }
        token = (a, Date().addingTimeInterval(Double(j["expires_in"].int ?? 3000)))
        return a
    }
    private func google(_ path: String, _ access: String, _ query: [String: String]) async throws -> JSON {
        var c = URLComponents(string: "https://www.googleapis.com/calendar/v3/" + path)!
        if !query.isEmpty { c.queryItems = query.map { URLQueryItem(name: $0.key, value: $0.value) } }
        var r = URLRequest(url: c.url!); r.setValue("Bearer " + access, forHTTPHeaderField: "Authorization")
        let (d, resp) = try await URLSession.shared.data(for: r)
        guard (resp as? HTTPURLResponse)?.statusCode == 200, let j = JSON.parse(d) else { throw AuthError.failed("google") }
        return j
    }

    /// The event happening now and the next one today, like the web Ambient agenda.
    func agenda(at now: Date = Date()) -> (current: CalEvent?, next: CalEvent?) {
        let timed = events.filter { !$0.allDay && $0.end > now }
        return (timed.first { $0.start <= now }, timed.first { $0.start > now && Calendar.current.isDate($0.start, inSameDayAs: now) })
    }
}

// MARK: Spotify (PKCE with the same public client as the web and Android apps)

struct Track: Equatable { var name: String, artist: String, art: URL?, duration: Double, position: Double, playing: Bool, observed: Date, url: URL? }

@MainActor final class SpotifyLink: NSObject, ObservableObject, ASWebAuthenticationPresentationContextProviding {
    static let client = "a0692352b3fa41a9beca1814d42f6aee"
    static let redirect = "https://stdgrid.vercel.app/spotify"
    @Published var track: Track?
    @Published var problem: String?
    @Published var linked = UserDefaults.standard.data(forKey: "spotify") != nil
    private var web: ASWebAuthenticationSession?
    private struct Tokens: Codable { var access: String, refresh: String, expires: Date }

    nonisolated func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        MainActor.assumeIsolated { UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow }.first ?? ASPresentationAnchor() }
    }

    func connect() {
        let verifier = (0..<64).map { _ in String("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".randomElement()!) }.joined()
        let challenge = Data(SHA256.hash(data: Data(verifier.utf8))).base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
        // The web callback page hands codes with an "sgios-" state back to studygrid://spotify-callback.
        let state = "sgios-" + (0..<32).map { _ in String(format: "%02x", UInt8.random(in: 0...255)) }.joined()
        var c = URLComponents(string: "https://accounts.spotify.com/authorize")!
        c.queryItems = [.init(name: "client_id", value: Self.client), .init(name: "response_type", value: "code"), .init(name: "redirect_uri", value: Self.redirect),
                        .init(name: "state", value: state), .init(name: "code_challenge_method", value: "S256"), .init(name: "code_challenge", value: challenge),
                        .init(name: "scope", value: "user-read-playback-state user-modify-playback-state")]
        let s = ASWebAuthenticationSession(url: c.url!, callbackURLScheme: "studygrid") { [weak self] url, _ in
            guard let self, let url, let items = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems,
                  items.first(where: { $0.name == "state" })?.value == state, let code = items.first(where: { $0.name == "code" })?.value, !code.isEmpty else { return }
            Task { @MainActor in
                do { try await self.exchange(["grant_type": "authorization_code", "code": code, "redirect_uri": Self.redirect, "code_verifier": verifier]); self.linked = true; self.problem = nil }
                catch { self.problem = "Spotify 연결에 실패했어요." }
            }
        }
        s.presentationContextProvider = self; s.prefersEphemeralWebBrowserSession = false; web = s; s.start()
    }
    func disconnect() { UserDefaults.standard.removeObject(forKey: "spotify"); linked = false; track = nil }

    private func exchange(_ form: [String: String]) async throws {
        var r = URLRequest(url: URL(string: "https://accounts.spotify.com/api/token")!)
        r.httpMethod = "POST"; r.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
        var all = form; all["client_id"] = Self.client
        r.httpBody = Data(all.map { $0.key + "=" + ($0.value.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? "") }.joined(separator: "&").utf8)
        let (d, resp) = try await URLSession.shared.data(for: r)
        guard (resp as? HTTPURLResponse)?.statusCode == 200, let j = JSON.parse(d), let a = j["access_token"].string else { throw AuthError.failed("spotify") }
        let old = UserDefaults.standard.data(forKey: "spotify").flatMap { try? JSONDecoder().decode(Tokens.self, from: $0) }
        let t = Tokens(access: a, refresh: j["refresh_token"].string ?? old?.refresh ?? "", expires: Date().addingTimeInterval(Double(j["expires_in"].int ?? 3600)))
        UserDefaults.standard.set(try? JSONEncoder().encode(t), forKey: "spotify")
    }
    private func access() async -> String? {
        guard let t = UserDefaults.standard.data(forKey: "spotify").flatMap({ try? JSONDecoder().decode(Tokens.self, from: $0) }) else { return nil }
        if t.expires > Date().addingTimeInterval(30) { return t.access }
        do { try await exchange(["grant_type": "refresh_token", "refresh_token": t.refresh]) } catch { problem = "Spotify 인증을 갱신하지 못했어요. 다시 연결해 주세요."; return nil }
        return UserDefaults.standard.data(forKey: "spotify").flatMap { try? JSONDecoder().decode(Tokens.self, from: $0) }?.access
    }
    private func player(_ path: String, _ method: String = "GET") async -> (Int, JSON)? {
        guard let a = await access() else { return nil }
        var r = URLRequest(url: URL(string: "https://api.spotify.com/v1/me/player" + path)!); r.httpMethod = method
        r.setValue("Bearer " + a, forHTTPHeaderField: "Authorization"); if method != "GET" { r.httpBody = Data() }
        guard let (d, resp) = try? await URLSession.shared.data(for: r) else { return nil }
        return ((resp as? HTTPURLResponse)?.statusCode ?? 0, JSON.parse(d) ?? .null)
    }
    func poll() async {
        guard linked, let (code, j) = await player("") else { return }
        if code == 204 { track = nil; return }
        guard code == 200, j["item"]["type"].string == "track" else { return }
        let i = j["item"]
        track = Track(name: i["name"].string ?? "", artist: i["artists"].array.compactMap { $0["name"].string }.joined(separator: ", "),
                      art: i["album"]["images"].array.first?["url"].string.flatMap(URL.init(string:)), duration: i["duration_ms"].double ?? 1,
                      position: j["progress_ms"].double ?? 0, playing: j["is_playing"].bool ?? false, observed: Date(), url: i["external_urls"]["spotify"].string.flatMap(URL.init(string:)))
    }
    func control(_ action: String) async {
        let r = await player("/" + action, action == "next" || action == "previous" ? "POST" : "PUT")
        if let c = r?.0, c == 403 { problem = "이 계정에서는 재생 제어가 제한돼요 (Premium 필요)." }
        if let c = r?.0, c == 404 { problem = "Spotify에서 재생 기기를 먼저 선택해 주세요." }
        try? await Task.sleep(nanoseconds: 400_000_000); await poll()
    }
}

struct NowPlaying: View {
    @ObservedObject var spotify: SpotifyLink
    var controls: Bool
    var ambient = false
    var body: some View {
        if let t = spotify.track {
            TimelineView(.periodic(from: .now, by: 1)) { ctx in
                let pos = min(t.duration, t.position + (t.playing ? ctx.date.timeIntervalSince(t.observed) * 1000 : 0))
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 14) {
                        AsyncImage(url: t.art) { $0.resizable().scaledToFill() } placeholder: { Color.secondary.opacity(0.2) }
                            .frame(width: ambient ? 72 : 56, height: ambient ? 72 : 56).clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        VStack(alignment: .leading, spacing: 3) {
                            Text(t.name).font(.system(size: ambient ? 19 : 16, weight: .semibold)).lineLimit(1)
                            Text(t.artist).font(.system(size: ambient ? 15 : 13)).opacity(0.6).lineLimit(1)
                        }
                    }
                    ProgressView(value: pos / max(1, t.duration)).tint(ambient ? .white.opacity(0.7) : .green)
                    if controls {
                        HStack(spacing: 28) {
                            Button { Task { await spotify.control("previous") } } label: { Image(systemName: "backward.fill") }
                            Button { Task { await spotify.control(t.playing ? "pause" : "play") } } label: { Image(systemName: t.playing ? "pause.fill" : "play.fill") }
                            Button { Task { await spotify.control("next") } } label: { Image(systemName: "forward.fill") }
                        }.font(.title3).buttonStyle(.plain)
                    }
                }
            }
        }
    }
}

// MARK: LIVE (child side): requests are polled while the app is open; the call itself is the web /live page.

struct LiveRequest: Identifiable, Equatable { var id: String, guardian: String, state: String, created: Date, waitUntil: Date? }

@MainActor final class LiveInbox: ObservableObject {
    @Published var request: LiveRequest?
    @Published var active: String?
    var activeToken = ""
    @Published var toast: String?
    static let ring: Double = 60, wait: Double = 120

    func poll(_ model: AppModel) async {
        guard active == nil, let owner = model.owner, let token = await model.auth.access() else { return }
        let since = ISO8601DateFormatter().string(from: Date().addingTimeInterval(-(Self.ring + Self.wait)))
        var r = URLRequest(url: URL(string: Config.supabase.absoluteString + "/rest/v1/live_requests?select=*&child_id=eq.\(owner)&state=in.(ringing,wait)&created_at=gt.\(since)&order=created_at.desc&limit=1")!)
        r.setValue(Config.key, forHTTPHeaderField: "apikey"); r.setValue("Bearer " + token, forHTTPHeaderField: "Authorization")
        guard let (d, resp) = try? await URLSession.shared.data(for: r), (resp as? HTTPURLResponse)?.statusCode == 200 else { return }
        let iso = ISO8601DateFormatter(); iso.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        let date = { (s: String?) -> Date? in s.flatMap { iso.date(from: $0) ?? ISO8601DateFormatter().date(from: $0) } }
        let row = (JSON.parse(d) ?? .null).array.first.flatMap { j -> LiveRequest? in
            guard let id = j["id"].string, let created = date(j["created_at"].string) else { return nil }
            return LiveRequest(id: id, guardian: j["guardian_name"].string ?? "보호자", state: j["state"].string ?? "", created: created, waitUntil: date(j["wait_until"].string))
        }
        if let row, (row.state == "ringing" && Date().timeIntervalSince(row.created) < Self.ring) || (row.state == "wait" && (row.waitUntil ?? .distantPast) > Date()) {
            if request != row { request = row }
        } else if request?.state == "ringing" || row == nil { request = nil }
    }

    func respond(_ answer: String, model: AppModel) async {
        guard let req = request, let token = await model.auth.access() else { return }
        var r = URLRequest(url: Config.supabase.appendingPathComponent("functions/v1/live"))
        r.httpMethod = "POST"; r.setValue(Config.key, forHTTPHeaderField: "apikey"); r.setValue("Bearer " + token, forHTTPHeaderField: "Authorization")
        r.setValue("application/json", forHTTPHeaderField: "Content-Type")
        r.httpBody = Data((["action": "respond", "id": .string(req.id), "answer": .string(answer)] as JSON).text.utf8)
        guard let (_, resp) = try? await URLSession.shared.data(for: r), (resp as? HTTPURLResponse)?.statusCode == 200 else { request = nil; toast = "요청 시간이 지났어요"; return }
        switch answer {
        case "accept": activeToken = token; active = req.id; request = nil
        case "wait": request?.state = "wait"; request?.waitUntil = Date().addingTimeInterval(Self.wait)
        default: request = nil
        }
    }
}

/// Incoming request sheet: 거절 / 잠시만요 / 수락 (no sound, as on the other platforms).
struct LiveRequestSheet: View {
    @EnvironmentObject var model: AppModel
    @ObservedObject var inbox: LiveInbox
    let req: LiveRequest
    var body: some View {
        VStack(spacing: 18) {
            ZStack { Circle().fill(Color(hex: "#6366f1").opacity(0.2)).frame(width: 96, height: 96); Text(String(req.guardian.prefix(1))).font(.largeTitle.weight(.semibold)) }
            Text("\(req.guardian)님이 LIVE를 요청했어요").font(.title2.weight(.semibold))
            Text(req.state == "wait" ? "잠시만요를 보냈어요 · 준비되면 수락해 주세요" : "영상만 · 소리 없음 · 녹화 안 함").foregroundStyle(.secondary)
            HStack(spacing: 16) {
                Button(role: .destructive) { Task { await inbox.respond("decline", model: model) } } label: { Label("거절", systemImage: "xmark").frame(maxWidth: .infinity) }.buttonStyle(.bordered)
                if req.state == "ringing" { Button { Task { await inbox.respond("wait", model: model) } } label: { Label("잠시만요", systemImage: "hand.raised").frame(maxWidth: .infinity) }.buttonStyle(.bordered) }
                Button { Task { await inbox.respond("accept", model: model) } } label: { Label("수락", systemImage: "video.fill").frame(maxWidth: .infinity) }.buttonStyle(.borderedProminent).tint(.green)
            }
            .controlSize(.large)
        }
        .padding(32)
        .presentationDetents([.height(320)])
        .interactiveDismissDisabled()
    }
}

/// The /live page with the signed-in session lent through window.StudyGridHost (as the Android app does).
struct LiveWebView: UIViewRepresentable {
    let id: String, token: String
    var close: () -> Void
    func makeCoordinator() -> Coordinator { Coordinator(close: close) }
    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.allowsInlineMediaPlayback = true
        config.mediaTypesRequiringUserActionForPlayback = []
        // The session is lent only to StudyGrid's own page (the navigation delegate keeps every other site out).
        let script = "if(location.origin==='https://stdgrid.vercel.app')window.StudyGridHost={token:function(){return \(JSON.quote(token))},close:function(){window.webkit.messageHandlers.studygrid.postMessage('close')}};"
        config.userContentController.addUserScript(WKUserScript(source: script, injectionTime: .atDocumentStart, forMainFrameOnly: true))
        config.userContentController.add(context.coordinator, name: "studygrid")
        let web = WKWebView(frame: .zero, configuration: config)
        web.uiDelegate = context.coordinator
        web.navigationDelegate = context.coordinator
        web.isOpaque = false; web.backgroundColor = .black
        web.load(URLRequest(url: URL(string: "https://stdgrid.vercel.app/live?role=child&id=" + id)!))
        return web
    }
    func updateUIView(_ view: WKWebView, context: Context) {}
    final class Coordinator: NSObject, WKScriptMessageHandler, WKUIDelegate, WKNavigationDelegate {
        let close: () -> Void
        init(close: @escaping () -> Void) { self.close = close }
        func userContentController(_ c: WKUserContentController, didReceive message: WKScriptMessage) { DispatchQueue.main.async { self.close() } }
        func webView(_ webView: WKWebView, requestMediaCapturePermissionFor origin: WKSecurityOrigin, initiatedByFrame frame: WKFrameInfo, type: WKMediaCaptureType, decisionHandler: @escaping (WKPermissionDecision) -> Void) {
            decisionHandler(type == .camera && origin.protocol == "https" && origin.host == "stdgrid.vercel.app" ? .grant : .deny)
        }
        /// Only StudyGrid's own pages load here; any other link is refused.
        func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
            let url = action.request.url
            decisionHandler(url?.scheme == "https" && url?.host == "stdgrid.vercel.app" || url?.scheme == "about" ? .allow : .cancel)
        }
    }
}
