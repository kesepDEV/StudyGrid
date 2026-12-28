import SwiftUI

/// Living Grid Ambient (same design as apps/web/app/ambient.tsx): the day as 288 five-minute cells,
/// one hero number, quiet text. Tap once for the menu.
struct AmbientView: View {
    @EnvironmentObject var model: AppModel
    var close: () -> Void
    @State var menu = false
    @State var touched = Date()
    @AppStorage("ambient-drift") var drift = true
    @AppStorage("ambient-brightness") var brightness = 60
    @AppStorage("ambient-night") var night = true
    @State var systemLowPower = ProcessInfo.processInfo.isLowPowerModeEnabled
    private var lowPower: Bool { night && systemLowPower }

    var body: some View {
        TimelineView(.periodic(from: .now, by: 1)) { ctx in
            let now = Int64(ctx.date.timeIntervalSince1970 * 1000)
            // 아이패드 전용 밝기 (웹·안드로이드와 따로)
            let shade = max(0.3, Double(brightness) / 100)
            GeometryReader { geo in
                let short = geo.size.height < 560, narrow = geo.size.width < geo.size.height
                let pad = max(24, geo.size.width * 0.05)
                let shift = drift && !lowPower ? CGFloat(Int(ctx.date.timeIntervalSince1970 / 60) % 5) : 0
                ZStack {
                    Color.black.ignoresSafeArea()
                    if !lowPower { Aura(color: accent, focusing: model.running != nil, shade: shade) }
                    Group {
                        if lowPower { NightFace(now: now, ctx: ctx.date) }
                        else if model.running != nil { FocusFace(now: now, date: ctx.date, accent: accent, narrow: narrow, short: short, width: geo.size.width) }
                        else { IdleFace(now: now, date: ctx.date, narrow: narrow, short: short, width: geo.size.width) }
                    }
                    .foregroundStyle(Color(white: shade))
                    .padding(pad)
                    .offset(x: shift, y: shift)
                    if menu { AmbientMenu(hide: { withAnimation(.easeInOut(duration: 0.4)) { menu = false } }, touch: { touched = Date() }, close: close, drift: $drift, lowPower: lowPower).transition(.opacity) }
                }
                .contentShape(Rectangle())
                .onTapGesture { withAnimation(.easeInOut(duration: 0.4)) { menu.toggle() }; touched = Date() }
            }
            .onChange(of: Int(ctx.date.timeIntervalSince1970)) { _, _ in
                if menu && Date().timeIntervalSince(touched) > 6 { withAnimation(.easeInOut(duration: 0.4)) { menu = false } }
            }
        }
        .statusBarHidden()
        .persistentSystemOverlays(.hidden)
        .preferredColorScheme(.dark)
        .onAppear { UIApplication.shared.isIdleTimerDisabled = true }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
        .onReceive(NotificationCenter.default.publisher(for: .NSProcessInfoPowerStateDidChange)) { _ in systemLowPower = ProcessInfo.processInfo.isLowPowerModeEnabled }
    }

    private var accent: Color { model.data.subject(model.running?.subject)?.tint ?? Color(hex: "#A78BFA") }
}

/// A slow light in the subject's colour while focusing, a cool one otherwise.
private struct Aura: View {
    let color: Color, focusing: Bool, shade: Double
    @State var breathe = false
    var body: some View {
        GeometryReader { g in
            let glow = focusing ? color : Color(hex: "#7888FF")
            RadialGradient(colors: [glow.opacity(0.12 + shade * 0.3), glow.opacity(0.04), .clear], center: focusing ? UnitPoint(x: 0.08, y: 1.05) : UnitPoint(x: 0.95, y: -0.1),
                           startRadius: 0, endRadius: max(g.size.width, g.size.height) * 0.62 * (breathe ? 1 : 0.8))
        }
        .ignoresSafeArea()
        .onAppear { withAnimation(.easeInOut(duration: 5).repeatForever(autoreverses: true)) { breathe = true } }
    }
}

/// Numbers change by fading in place, never sliding.
private struct Quiet: ViewModifier {
    let value: String
    func body(content: Content) -> some View { content.contentTransition(.opacity).animation(.easeInOut(duration: 0.7), value: value) }
}
private extension View { func quiet(_ v: String) -> some View { modifier(Quiet(value: v)) } }

private func clock(_ d: Date) -> String { let f = DateFormatter(); f.dateFormat = "HH:mm"; return f.string(from: d) }
private func amountText(_ minutes: Double) -> Text {
    let m = Int(minutes), unit = Font.system(size: 18, weight: .regular)
    let big = Font.system(size: 46, weight: .light).monospacedDigit()
    var t = Text("")
    if m >= 60 { t = t + Text("\(m / 60)").font(big) + Text("시간 ").font(unit).foregroundColor(.white.opacity(0.6)) }
    return t + Text("\(m % 60)").font(big) + Text("분").font(unit).foregroundColor(.white.opacity(0.6))
}

private struct FocusFace: View {
    @EnvironmentObject var model: AppModel
    let now: Int64, date: Date, accent: Color, narrow: Bool, short: Bool, width: CGFloat
    var body: some View {
        if let r = model.running { face(r) }
    }
    @ViewBuilder private func face(_ r: Running) -> some View {
        let live = model.live(now)
        let today = Core.shared.totals(data: live, from: Clock.key(), to: Clock.key()).values.reduce(0, +)
        let goal = model.data.courses.reduce(0) { $0 + (model.data.goals[$1.id] ?? 0) }
        let plan = model.data.plans.first { $0.id == r.planId }
        let sec = r.elapsed(now) / 1000
        let hero = min(narrow ? width * 0.3 : width * 0.2, 300)
        VStack(alignment: .leading, spacing: 24) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 6) {
                    HStack(spacing: 10) { Circle().fill(accent).frame(width: 10, height: 10); Text((model.data.subject(r.subject)?.name ?? "공부") + (r.paused ? " · 일시정지" : " 집중 중")).font(.system(size: 20, weight: .medium)) }
                    if let plan { Text(plan.title).font(.system(size: 17)).opacity(0.6).lineLimit(1) }
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 4) { Text(clock(date)).font(.system(size: 34, weight: .light)).monospacedDigit().quiet(clock(date)); Text(Clock.label(Clock.key(date))).font(.system(size: 15)).opacity(0.6) }
            }
            Spacer(minLength: 0)
            let layout = narrow ? AnyLayout(VStackLayout(alignment: .leading, spacing: 36)) : AnyLayout(HStackLayout(alignment: .center, spacing: 40))
            layout {
                VStack(alignment: .leading, spacing: 18) {
                    HStack(alignment: .top, spacing: hero * 0.06) {
                        let main = String(format: "%d:%02d", sec / 3600, sec % 3600 / 60)
                        Text(main).font(.system(size: hero, weight: .ultraLight)).monospacedDigit().tracking(-hero * 0.04).lineLimit(1).minimumScaleFactor(0.5).quiet(main)
                        let s = String(format: "%02d", sec % 60)
                        Text(s).font(.system(size: hero * 0.24, weight: .light)).monospacedDigit().foregroundStyle(accent.opacity(0.85)).padding(.top, hero * 0.12).quiet(s)
                    }
                    if let plan {
                        let pct = min(1, Double(sec) / 60 / Double(max(1, plan.estimate)))
                        GeometryReader { g in ZStack(alignment: .leading) { Capsule().fill(.white.opacity(0.15)); Capsule().fill(accent).frame(width: g.size.width * pct) } }.frame(width: hero * 2.4, height: 3)
                        Text("계획 \(hm(Double(plan.estimate))) 중 \(Int(pct * 100))%").font(.system(size: 15)).opacity(0.6)
                    }
                }
                if !narrow { Spacer() }
                VStack(alignment: .leading, spacing: 6) {
                    Text("오늘 공부").font(.system(size: 13, weight: .medium)).opacity(0.55)
                    amountText(today).quiet(hm(today))
                    if goal > 0 && AmbientPrefs.on("ambient-show-goal") { Text("목표의 \(Int(today / Double(goal) * 100))%").font(.system(size: 15)).opacity(0.6) }
                    AgendaBlock(date: date).padding(.top, 22)
                    AmbientMusic().padding(.top, 22)
                }
                .frame(width: narrow ? nil : 280, alignment: .leading)
            }
            Spacer(minLength: 0)
            if AmbientPrefs.on("ambient-show-ribbon") { Ribbon(data: live, now: now, date: date) }
        }
    }
}

private struct IdleFace: View {
    @EnvironmentObject var model: AppModel
    let now: Int64, date: Date, narrow: Bool, short: Bool, width: CGFloat
    var body: some View {
        let today = Core.shared.totals(data: model.data, from: Clock.key(), to: Clock.key()).values.reduce(0, +)
        let goal = model.data.courses.reduce(0) { $0 + (model.data.goals[$1.id] ?? 0) }
        let monday = Clock.monday(of: Clock.key(date))
        let days = (0..<7).map { Clock.add(monday, days: $0) }
        let week = Core.shared.perDay(data: model.data, days: days)
        let hero = min(narrow ? width * 0.3 : width * 0.2, 300)
        VStack(alignment: .leading, spacing: 24) {
            Spacer(minLength: 0)
            let layout = narrow ? AnyLayout(VStackLayout(alignment: .leading, spacing: 40)) : AnyLayout(HStackLayout(alignment: .center, spacing: 40))
            layout {
                VStack(alignment: .leading, spacing: 12) {
                    Text(Clock.label(Clock.key(date))).font(.system(size: 17)).opacity(0.6)
                    Text(clock(date)).font(.system(size: hero, weight: .ultraLight)).monospacedDigit().tracking(-hero * 0.04).lineLimit(1).minimumScaleFactor(0.5).quiet(clock(date))
                    HStack(alignment: .lastTextBaseline, spacing: 28) {
                        VStack(alignment: .leading, spacing: 6) { Text("오늘 공부").font(.system(size: 13, weight: .medium)).opacity(0.55); amountText(today).quiet(hm(today)) }
                        if goal > 0 && AmbientPrefs.on("ambient-show-goal") { Text("목표의 \(Int(today / Double(goal) * 100))%").font(.system(size: 15)).opacity(0.6) }
                    }
                }
                if !narrow { Spacer() }
                VStack(alignment: .leading, spacing: 10) {
                    if AmbientPrefs.on("ambient-show-week") {
                    Text("이번 주 · " + hm(week.reduce(0, +))).font(.system(size: 13, weight: .medium)).opacity(0.55)
                    let top = max(1, week.max() ?? 1), idx = days.firstIndex(of: Clock.key(date)) ?? 0
                    HStack(alignment: .bottom, spacing: 10) {
                        ForEach(0..<7, id: \.self) { i in
                            VStack(spacing: 6) {
                                RoundedRectangle(cornerRadius: 5).fill(.white.opacity(i == idx ? 0.95 : 0.28)).frame(height: max(3, 90 * week[i] / top))
                                Text(["월", "화", "수", "목", "금", "토", "일"][i]).font(.system(size: 12)).opacity(i == idx ? 0.9 : 0.45)
                            }.frame(maxWidth: .infinity)
                        }
                    }.frame(height: 112, alignment: .bottom)
                    }
                    AgendaBlock(date: date).padding(.top, 22)
                    AmbientMusic().padding(.top, 22)
                }
                .frame(width: narrow ? nil : 280)
            }
            Spacer(minLength: 0)
            if AmbientPrefs.on("ambient-show-ribbon") { Ribbon(data: model.data, now: now, date: date) }
        }
    }
}

private struct NightFace: View {
    @EnvironmentObject var model: AppModel
    let now: Int64, ctx: Date
    var body: some View {
        let red = Color(hex: "#B3261E")
        let today = Core.shared.totals(data: model.live(now), from: Clock.key(), to: Clock.key()).values.reduce(0, +)
        let text = model.running.map { r -> String in let m = r.elapsed(now) / 60000; return String(format: "%d:%02d", m / 60, m % 60) } ?? clock(ctx)
        VStack {
            Spacer()
            Text(text).font(.system(size: 180, weight: .ultraLight)).monospacedDigit().minimumScaleFactor(0.4).quiet(text)
            Text("오늘 " + hm(today)).font(.system(size: 17)).padding(.top, 8)
            Spacer()
        }
        .frame(maxWidth: .infinity)
        .foregroundStyle(red)
    }
}

/// The event happening now, or the next one today.
private struct AgendaBlock: View {
    @EnvironmentObject var calendar: CalendarFeed
    @AppStorage("ambient-show-calendar") var show = true
    let date: Date
    var body: some View {
        let a = calendar.agenda(at: date), lead = a.current ?? a.next
        if show && (calendar.status == "연결됨" || lead != nil) {
            VStack(alignment: .leading, spacing: 4) {
                Text(lead != nil && lead == a.current ? "지금 일정" : "다음").font(.system(size: 13, weight: .medium)).opacity(0.55)
                if let e = lead {
                    Text(e.title).font(.system(size: 19, weight: .medium)).lineLimit(2)
                    Text(e == a.current ? clock(e.end) + "까지" : clock(e.start) + " – " + clock(e.end)).font(.system(size: 15)).monospacedDigit().opacity(0.6)
                } else { Text("예정된 일정이 없어요").font(.system(size: 15)).opacity(0.6) }
            }
        }
    }
}

private struct AmbientMusic: View {
    @EnvironmentObject var spotify: SpotifyLink
    @AppStorage("ambient-show-music") var show = true
    var body: some View { if show { NowPlaying(spotify: spotify, controls: false, ambient: true) } }
}

/// Today's 288 five-minute cells, painted in subject colours, with a breathing neon cursor at now.
private struct Ribbon: View {
    @EnvironmentObject var model: AppModel
    @EnvironmentObject var calendar: CalendarFeed
    let data: StudyData, now: Int64, date: Date
    @State var glow = false
    var body: some View {
        let cells = Core.shared.dayCells(data: data, day: Clock.key(date))
        let colors = Dictionary(uniqueKeysWithValues: model.data.subjects.map { ($0.id, $0.tint) })
        let c = Calendar.current.dateComponents([.hour, .minute, .second], from: date)
        let slot = Double(c.hour! * 12) + (Double(c.minute!) + Double(c.second!) / 60) / 5
        let start = Calendar.current.startOfDay(for: date)
        let events = calendar.events.filter { !$0.allDay && $0.end > start && $0.start < start.addingTimeInterval(86400) }
        VStack(spacing: 8) {
            if !events.isEmpty {
                GeometryReader { g in
                    ForEach(events) { e in
                        let from = max(0, e.start.timeIntervalSince(start) / 300), to = min(288, e.end.timeIntervalSince(start) / 300)
                        Text(e.title).font(.system(size: 11, weight: .medium)).opacity(0.66).lineLimit(1).padding(.leading, 6).padding(.top, 2)
                            .frame(width: max(0, g.size.width * (to - from) / 288), height: 20, alignment: .topLeading)
                            .overlay(UnevenRoundedRectangle(topLeadingRadius: 6, topTrailingRadius: 6).stroke(.white.opacity(0.4), lineWidth: 1).padding(.bottom, -1))
                            .clipped()
                            .offset(x: g.size.width * from / 288)
                    }
                }
                .frame(height: 20)
            }
            GeometryReader { g in
                let w = g.size.width / 288
                ZStack(alignment: .leading) {
                    Canvas { ctx, size in
                        for i in 0..<288 {
                            let rect = CGRect(x: CGFloat(i) * w, y: 0, width: max(1, w - 1), height: size.height)
                            if let s = cells[i]?.subject, let col = colors[s] { ctx.fill(Path(rect), with: .color(col.opacity(0.92))) }
                            else { ctx.fill(Path(rect), with: .color(.white.opacity(Double(i) < slot ? 0.08 : 0.035))) }
                        }
                    }
                    Rectangle().fill(.white).frame(width: 2, height: g.size.height + 12)
                        .shadow(color: .white.opacity(glow ? 0.9 : 0.4), radius: glow ? 8 : 3)
                        .opacity(glow ? 1 : 0.72)
                        .offset(x: CGFloat(slot) * w - 1)
                }
            }
            .frame(height: 40)
            HStack { ForEach(["00", "06", "12", "18", "24"], id: \.self) { h in Text(h).font(.system(size: 11)).monospacedDigit().opacity(0.4); if h != "24" { Spacer() } } }
        }
        .onAppear { withAnimation(.easeInOut(duration: 2.25).repeatForever(autoreverses: true)) { glow = true } }
    }
}

/// The tap menu: start or end focus, position drift, leave.
private struct AmbientMenu: View {
    @EnvironmentObject var model: AppModel
    @EnvironmentObject var spotify: SpotifyLink
    var hide: () -> Void, touch: () -> Void, close: () -> Void
    @Binding var drift: Bool
    let lowPower: Bool
    var body: some View {
        VStack(spacing: 18) {
            if let r = model.running {
                Button { model.finish(); hide() } label: {
                    HStack(spacing: 10) { RoundedRectangle(cornerRadius: 2).fill(Color(hex: "#F87171")).frame(width: 11, height: 11); Text("\(model.data.subject(r.subject)?.name ?? "공부") 집중 종료") }
                        .padding(.horizontal, 20).padding(.vertical, 12).background(.white.opacity(0.08), in: Capsule())
                }
                Button(r.paused ? "재개" : "일시정지") { r.paused ? model.resume() : model.pause(); touch() }
            } else {
                Text("집중 시작").font(.system(size: 13)).opacity(0.6)
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(model.data.courses) { s in
                            Button { model.start(s.id); hide() } label: {
                                HStack(spacing: 8) { Circle().fill(s.tint).frame(width: 8, height: 8); Text(s.name) }
                                    .padding(.horizontal, 16).padding(.vertical, 10).background(.white.opacity(0.08), in: Capsule())
                            }
                        }
                    }.padding(.horizontal, 4)
                }.frame(maxWidth: 520).fixedSize(horizontal: false, vertical: true)
            }
            if spotify.track != nil { NowPlaying(spotify: spotify, controls: true, ambient: true).frame(width: 360) }
            Divider().overlay(.white.opacity(0.1)).frame(width: 360)
            HStack(spacing: 24) {
                Toggle("위치 이동", isOn: $drift).disabled(lowPower).fixedSize().onChange(of: drift) { _, _ in touch() }
                Button("종료", action: close)
            }
        }
        .foregroundStyle(.white.opacity(0.85))
        .buttonStyle(.plain)
        .padding(26)
        .background(Color(white: 0.06).opacity(0.88), in: RoundedRectangle(cornerRadius: 26, style: .continuous))
        .contentShape(Rectangle())
        .onTapGesture { touch() }
    }
}

/// 아이패드 전용 Ambient 표시 항목 (UserDefaults, 동기화하지 않음). 설정 화면의 @AppStorage와 같은 키.
enum AmbientPrefs {
    static func on(_ key: String) -> Bool { UserDefaults.standard.object(forKey: key) as? Bool ?? true }
}
