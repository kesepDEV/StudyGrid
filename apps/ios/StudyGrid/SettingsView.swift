import SwiftUI

struct SettingsView: View {
    @EnvironmentObject var model: AppModel
    @AppStorage("aura-on") var auraOn = true
    @AppStorage("aura-theme") var auraTheme = AuraTheme.dream.rawValue
    @AppStorage("aura-motion") var auraMotion = true
    @AppStorage("nickname") var nickname = ""
    // Ambient · 이 아이패드 전용 (동기화하지 않음)
    @AppStorage("ambient-brightness") var ambBrightness = 60
    @AppStorage("ambient-show-calendar") var ambCalendar = true
    @AppStorage("ambient-show-music") var ambMusic = true
    @AppStorage("ambient-show-week") var ambWeek = true
    @AppStorage("ambient-show-goal") var ambGoal = true
    @AppStorage("ambient-show-ribbon") var ambRibbon = true
    @AppStorage("ambient-drift") var ambDrift = true
    @AppStorage("ambient-night") var ambNight = true
    @EnvironmentObject var calendar: CalendarFeed
    @EnvironmentObject var spotify: SpotifyLink
    @State var editing: Subject?
    @State var adding = false

    var body: some View {
        Form {
            Section("계정") {
                if let a = model.account {
                    LabeledContent("Google 계정", value: a.email ?? a.name ?? "로그인됨")
                    LabeledContent("동기화", value: model.status)
                    Button("지금 동기화") { model.syncNow() }
                    Button("로그아웃", role: .destructive) { model.signOut() }
                } else {
                    Text("로그인하면 웹·안드로이드와 기록이 동기화돼요.").foregroundStyle(.secondary)
                    Button { model.signIn() } label: { Label("Google로 로그인", systemImage: "person.crop.circle.badge.plus") }
                }
            }
            Section("연결") {
                LabeledContent("Google Calendar", value: model.account == nil ? "로그인 필요" : calendar.status)
                if calendar.status == "미연결" { Text("캘린더는 웹(stdgrid.vercel.app)에서 한 번 연결하면 아이패드에서도 보여요.").font(.footnote).foregroundStyle(.secondary) }
                Button("캘린더 새로고침") { Task { await calendar.refresh(model, force: true) } }.disabled(model.account == nil)
                if spotify.linked {
                    LabeledContent("Spotify", value: spotify.track.map { "재생 중 · " + $0.name } ?? "연결됨")
                    Button("Spotify 연결 해제", role: .destructive) { spotify.disconnect() }
                } else {
                    Button { spotify.connect() } label: { Label("Spotify 연결", systemImage: "music.note") }
                }
                if let p = spotify.problem { Text(p).font(.footnote).foregroundStyle(.red) }
            }
            Section {
                TextField("부를 이름 (비워두면 이름 없이)", text: $nickname)
                Toggle("배경 색", isOn: $auraOn)
                if auraOn {
                    Picker("테마", selection: $auraTheme) { ForEach(AuraTheme.allCases) { t in Text(t.title).tag(t.rawValue) } }
                    Toggle("천천히 움직이기", isOn: $auraMotion)
                }
            } header: { Text("홈 화면") } footer: { Text("홈 인사말은 시간, 집중 상태, 오늘 진행률, 다음 계획·일정을 보고 10분마다 바뀌어요.") }
            Section {
                Toggle("쉬는 중에도 오늘 계획 표시", isOn: Binding(get: { Glance.lockScreenToday }, set: { UserDefaults.standard.set($0, forKey: "lockscreen-today"); model.refreshGlance() }))
                LabeledContent("홈 화면 위젯", value: WidgetSnapshot.shared ? "연결됨" : "데이터 공유 안 됨")
                if !WidgetSnapshot.shared { Text(WidgetSnapshot.group + " · " + (Bundle.main.bundleIdentifier ?? "") + " · 프로필 " + WidgetSnapshot.provisionedGroups().joined(separator: ",")).font(.caption2).foregroundStyle(.secondary).textSelection(.enabled) }
            } header: { Text("잠금화면 · 위젯") } footer: { Text("집중 중엔 항상 타이머·계획 진도·남은 시간이 뜨고, 이걸 켜두면 쉬는 동안에도 오늘 남은 계획과 다음 일정이 보여요. 앱을 연 상태에서 새로 띄울 수 있어요.") }
            Section {
                LabeledContent("텍스트 밝기", value: "\(ambBrightness)%")
                Slider(value: Binding(get: { Double(ambBrightness) }, set: { ambBrightness = Int($0) }), in: 30...100, step: 5)
                Toggle("지금·다음 일정", isOn: $ambCalendar)
                Toggle("재생 중인 음악", isOn: $ambMusic)
                Toggle("이번 주 그래프", isOn: $ambWeek)
                Toggle("오늘 목표 %", isOn: $ambGoal)
                Toggle("하루 리본(5분 칸)", isOn: $ambRibbon)
                Toggle("위치 이동 (화면 잔상 방지)", isOn: $ambDrift)
                Toggle("저전력 모드일 때 빨간 야간 화면", isOn: $ambNight)
            } header: { Text("Ambient · 이 아이패드") } footer: { Text("이 설정은 아이패드에만 적용돼요. 웹·안드로이드의 Ambient 설정과 따로예요.") }
            Section("과목") {
                ForEach(model.data.subjects.filter { !$0.archived }) { s in
                    Button { editing = s } label: {
                        HStack { Circle().fill(s.tint).frame(width: 12, height: 12); Text(s.name); Spacer(); Image(systemName: "chevron.right").font(.caption).foregroundStyle(.tertiary) }
                            .contentShape(Rectangle())
                    }.buttonStyle(.plain)
                }
                Button { adding = true } label: { Label("과목 추가", systemImage: "plus") }
                let archived = model.data.subjects.filter(\.archived)
                if !archived.isEmpty {
                    DisclosureGroup("보관한 과목 \(archived.count)개") {
                        ForEach(archived) { s in
                            HStack { Circle().fill(s.tint).frame(width: 10, height: 10); Text(s.name); Spacer()
                                Button("복원") { model.data.upsertSubject(id: s.id, name: s.name, color: s.color, archived: false) } }
                        }
                    }
                }
            }
            FeedbackSection()
            Section("정보") {
                LabeledContent("버전", value: (Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String) ?? "-")
                LabeledContent("기기", value: "iPad")
            }
        }
        .scrollContentBackground(.hidden)
        .background(AuraBackground())
        .navigationTitle("설정")
        .sheet(item: $editing) { s in SubjectEditor(subject: s) }
        .sheet(isPresented: $adding) { SubjectEditor(subject: nil) }
    }
}

/// Testers' notes go to the feedback table (insert-only), as on the web.
struct FeedbackSection: View {
    @EnvironmentObject var model: AppModel
    @State var text = ""
    @State var state = ""
    @State var sending = false
    var body: some View {
        Section {
            TextField("불편한 점, 버그, 있었으면 하는 기능", text: $text, axis: .vertical).lineLimit(3...8)
            Button(sending ? "보내는 중…" : "의견 보내기") { Task { await send() } }.disabled(sending || text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            if !state.isEmpty { Text(state).font(.footnote).foregroundStyle(.secondary) }
        } header: { Text("의견 보내기") }
    }
    private func send() async {
        sending = true; defer { sending = false }
        var r = URLRequest(url: URL(string: Config.supabase.absoluteString + "/rest/v1/feedback")!)
        r.httpMethod = "POST"; r.setValue(Config.key, forHTTPHeaderField: "apikey"); r.setValue("application/json", forHTTPHeaderField: "Content-Type"); r.setValue("return=minimal", forHTTPHeaderField: "Prefer")
        if let token = await model.auth.access() { r.setValue("Bearer " + token, forHTTPHeaderField: "Authorization") }
        let body: JSON = ["message": .string(String(text.trimmingCharacters(in: .whitespacesAndNewlines).prefix(2000))), "platform": "ipad", "version": .string((Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String) ?? "-")]
        r.httpBody = Data(body.text.utf8)
        let code = ((try? await URLSession.shared.data(for: r))?.1 as? HTTPURLResponse)?.statusCode ?? 0
        if (200..<300).contains(code) { text = ""; state = "고마워요! 잘 받았어요." } else { state = "보내지 못했어요. 인터넷 연결을 확인해 주세요." }
    }
}

struct SubjectEditor: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.dismiss) private var dismiss
    let subject: Subject?
    @State var name = ""
    @State var color = "#6366f1"
    static let palette = ["#6366f1", "#8b5cf6", "#ec4899", "#ef4444", "#f97316", "#db7c30", "#eab308", "#a3e635", "#22c55e", "#0d9488", "#06b6d4", "#3b82f6", "#64748b"]
    var body: some View {
        NavigationStack {
            Form {
                TextField("과목 이름", text: $name)
                Section("색") {
                    LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 7), spacing: 14) {
                        ForEach(Self.palette, id: \.self) { c in
                            Circle().fill(Color(hex: c)).frame(width: 34, height: 34)
                                .overlay(Circle().strokeBorder(Color.primary, lineWidth: color.lowercased() == c ? 3 : 0))
                                .onTapGesture { color = c }
                        }
                    }.padding(.vertical, 6)
                }
                if let s = subject {
                    Section { Button("과목 보관", role: .destructive) { model.data.upsertSubject(id: s.id, name: s.name, color: s.color, archived: true); dismiss() } }
                    footer: { Text("보관해도 기록은 남아요. 설정에서 다시 복원할 수 있어요.") }
                }
            }
            .navigationTitle(subject == nil ? "과목 추가" : "과목 수정").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("취소") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("저장") { model.data.upsertSubject(id: subject?.id, name: String(name.trimmingCharacters(in: .whitespaces).prefix(40)), color: color, archived: false); dismiss() }
                        .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
            .onAppear { name = subject?.name ?? ""; color = subject?.color.lowercased() ?? Self.palette.randomElement()! }
        }
    }
}
