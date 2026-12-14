import Foundation
import AuthenticationServices
import CryptoKit
import UIKit

enum Config {
    static let supabase = URL(string: "https://qexmwbgaeoheojtwdqwc.supabase.co")!
    /// The project's publishable key: public by design (the web app ships the same key).
    static let key = "sb_publishable_LH3iM9N1iM9QGIP1YW-3rQ_J2l_s22z"
    static let callback = "studygrid://auth-callback"
}

struct AuthSession: Codable, Equatable {
    var access: String, refresh: String, expires: Int64, userId: String, email: String?, name: String?
}

enum AuthError: LocalizedError {
    case cancelled, failed(String)
    var errorDescription: String? {
        switch self { case .cancelled: return "Google 로그인이 취소됐어요."; case .failed(let m): return m }
    }
}

/// Google sign-in through Supabase (PKCE) in the system browser sheet, and token refresh.
/// Supabase must list studygrid://auth-callback under Auth › URL Configuration › Redirect URLs.
@MainActor final class Auth: NSObject, ASWebAuthenticationPresentationContextProviding {
    private(set) var session: AuthSession? = Auth.load()
    private var refreshing: Task<AuthSession?, Never>?
    private var web: ASWebAuthenticationSession?

    nonisolated func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        MainActor.assumeIsolated {
            UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow }.first ?? ASPresentationAnchor()
        }
    }

    func signIn() async throws -> AuthSession {
        let verifier = Auth.random(48)
        let challenge = Data(SHA256.hash(data: Data(verifier.utf8))).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
        var c = URLComponents(url: Config.supabase.appendingPathComponent("auth/v1/authorize"), resolvingAgainstBaseURL: false)!
        c.queryItems = [.init(name: "provider", value: "google"), .init(name: "redirect_to", value: Config.callback),
                        .init(name: "code_challenge", value: challenge), .init(name: "code_challenge_method", value: "s256"),
                        .init(name: "prompt", value: "select_account")]
        let back: URL = try await withCheckedThrowingContinuation { cont in
            let s = ASWebAuthenticationSession(url: c.url!, callbackURLScheme: "studygrid") { url, error in
                if let url { cont.resume(returning: url) }
                else if (error as? ASWebAuthenticationSessionError)?.code == .canceledLogin { cont.resume(throwing: AuthError.cancelled) }
                else { cont.resume(throwing: AuthError.failed(error?.localizedDescription ?? "Google 로그인에 실패했어요.")) }
            }
            s.presentationContextProvider = self
            s.prefersEphemeralWebBrowserSession = false
            web = s
            s.start()
        }
        let items = URLComponents(url: back, resolvingAgainstBaseURL: false)?.queryItems ?? []
        if let e = items.first(where: { $0.name == "error_description" || $0.name == "error" })?.value { throw AuthError.failed("Google 인증에 실패했어요: \(e)") }
        guard let code = items.first(where: { $0.name == "code" })?.value else { throw AuthError.failed("로그인 응답에 코드가 없어요. Supabase Redirect URL 설정을 확인해 주세요.") }
        let s = try await token(grant: "pkce", body: ["auth_code": .string(code), "code_verifier": .string(verifier)])
        store(s)
        return s
    }

    func signOut() { session = nil; UserDefaults.standard.removeObject(forKey: "auth") }

    /// A usable access token; refreshes once even when several callers ask at the same time.
    func access() async -> String? {
        guard let s = session else { return nil }
        if s.expires > Int64(Date().timeIntervalSince1970) + 60 { return s.access }
        if let t = refreshing { return await t.value?.access }
        let t = Task { () -> AuthSession? in
            do { let n = try await token(grant: "refresh_token", body: ["refresh_token": .string(s.refresh)]); store(n); return n }
            catch AuthError.failed(let m) where m.hasPrefix("4") { signOut(); return nil }
            catch { return nil }
        }
        refreshing = t
        let r = await t.value
        refreshing = nil
        return r?.access
    }

    private func token(grant: String, body: JSON) async throws -> AuthSession {
        var r = URLRequest(url: URL(string: Config.supabase.absoluteString + "/auth/v1/token?grant_type=" + grant)!)
        r.httpMethod = "POST"; r.setValue(Config.key, forHTTPHeaderField: "apikey"); r.setValue("application/json", forHTTPHeaderField: "Content-Type")
        r.httpBody = Data(body.text.utf8)
        let (data, response) = try await URLSession.shared.data(for: r)
        let code = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard code == 200, let j = JSON.parse(data), let access = j["access_token"].string, let refresh = j["refresh_token"].string, let user = j["user"]["id"].string
        else { throw AuthError.failed("\(code) 로그인 세션을 받지 못했어요.") }
        let expires = j["expires_at"].int64 ?? Int64(Date().timeIntervalSince1970) + Int64(j["expires_in"].int ?? 3600)
        let meta = j["user"]["user_metadata"]
        return AuthSession(access: access, refresh: refresh, expires: expires, userId: user, email: j["user"]["email"].string, name: meta["full_name"].string ?? meta["name"].string)
    }

    private func store(_ s: AuthSession) { session = s; UserDefaults.standard.set(try? JSONEncoder().encode(s), forKey: "auth") }
    private static func load() -> AuthSession? { UserDefaults.standard.data(forKey: "auth").flatMap { try? JSONDecoder().decode(AuthSession.self, from: $0) } }
    private static func random(_ n: Int) -> String {
        let chars = Array("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~")
        return String((0..<n).map { _ in chars.randomElement()! })
    }
}
