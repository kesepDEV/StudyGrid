import SwiftUI

/// "Today Stack": the home screen as glass cards over today's colours.
/// Now (timer or quick start) · today's rings · this week · what comes next · the day's 288 cells.
struct HomeView: View {
    @EnvironmentObject var model: AppModel
    @EnvironmentObject var calendar: CalendarFeed
    @AppStorage("nickname") var nickname = ""
    @State var ambient = ProcessInfo.processInfo.arguments.contains("-ambient")
    @State var records = false
    @State var adding: Plan?

    var body: some View {
        GeometryReader { geo in
            let wide = geo.size.width > (ProcessInfo.processInfo.arguments.contains("-wide") ? 900 : 1100)
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    header
                    LongRunCard()
                    if wide {
                        HStack(alignment: .top, spacing: 16) {
                            NowCard().frame(width: geo.size.width * 0.4)
                            VStack(spacing: 16) { TodayRings(); WeekCard() }.frame(maxWidth: .infinity)
                            NextCard(add: add).frame(width: geo.size.width * 0.25)
                        }
                        .frame(minHeight: max(520, geo.size.height - 290))
                    } else {
                        NowCard()
                        HStack(alignment: .top, spacing: 16) { TodayRings(); WeekCard() }
                        NextCard(add: add)
                    }
                    RibbonCard { records = true }
                }
                .padding(.horizontal, 28).padding(.bottom, 28).padding(.top, 8)
            }
            .background(AuraBackground())
        }
        .toolbar(.hidden, for: .navigationBar)
        .fullScreenCover(isPresented: $ambient) { AmbientView(close: { ambient = false }) }
        .sheet(isPresented: $records) { NavigationStack { RecordView() } }
        .sheet(item: $adding) { p in PlanEditor(plan: p) }
    }

    private func add() { adding = Plan(["day": .string(Clock.key()), "subject": .str(model.data.courses.first?.id)]) }

    private var header: some View {
        HStack(alignment: .bottom) {
            TimelineView(.periodic(from: .now, by: 60)) { ctx in
                let g = Greeting.make(model: model, events: calendar.events, now: ctx.date, name: nickname)
                VStack(alignment: .leading, spacing: 3) {
                    Text(Clock.label(Clock.key(ctx.date))).font(.subheadline.weight(.semibold)).foregroundStyle(.secondary)
                    Text(g.title).font(.system(size: 32, weight: .bold)).tracking(-0.6).lineLimit(1).minimumScaleFactor(0.7)
                        .contentTransition(.opacity).animation(.easeInOut(duration: 0.8), value: g.title)
                    Text(g.subtitle).font(.callout).foregroundStyle(.secondary).lineLimit(2)
                        .contentTransition(.opacity).animation(.easeInOut(duration: 0.8), value: g.subtitle)
                }
            }
            Spacer()
            HStack(spacing: 10) {
                Label(model.status, systemImage: model.account == nil ? "icloud.slash" : "arrow.triangle.2.circlepath")
                    .font(.footnote.weight(.medium)).foregroundStyle(.secondary).lineLimit(1)
                    .padding(.horizontal, 14).frame(height: 44).glassPill(Capsule())
                Button { ambient = true } label: { Image(systemName: "moon.stars.fill").font(.title3).frame(width: 44, height: 44) }
                    .buttonStyle(.plain).glassPill(Circle()).accessibilityLabel("Ambient")
            }
        }
    }
}

// MARK: Now

struct NowCard: View {
    @EnvironmentObject var model: AppModel
    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            if let r = model.running { focusing(r) } else { idle }
        }
        .padding(26)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .glassCard(32)
    }

    @ViewBuilder private func focusing(_ r: Running) -> some View {
        let s = model.data.subject(r.subject), tint = s?.tint ?? .accentColor
        let plan = model.data.plans.first { $0.id == r.planId }
        HStack {
            HStack(spacing: 8) {
                Circle().fill(tint).frame(width: 10, height: 10).shadow(color: tint.opacity(0.6), radius: 4)
                Text((s?.name ?? "공부") + (r.paused ? " · 일시정지" : " 집중 중")).font(.headline)
            }
            Spacer()
            if let plan { Text(plan.title).font(.subheadline).foregroundStyle(.secondary).lineLimit(1) }
        }
        TimelineView(.periodic(from: .now, by: 1)) { ctx in
            let now = Int64(ctx.date.timeIntervalSince1970 * 1000)
            let ms = r.elapsed(now), sec = ms / 1000
            let goal = plan.map { Double($0.estimate) * 60 } ?? 3600
            let spentBefore = plan.map { model.data.spent($0) } ?? 0
            let pct = min(1, (spentBefore + Double(sec)) / goal)
            ZStack {
                Circle().stroke(Color.primary.opacity(0.08), lineWidth: 16)
                Circle().trim(from: 0, to: pct).stroke(tint, style: StrokeStyle(lineWidth: 16, lineCap: .round)).rotationEffect(.degrees(-90))
                    .animation(.easeInOut(duration: 0.8), value: pct)
                VStack(spacing: 8) {
                    HStack(alignment: .top, spacing: 4) {
                        let main = String(format: "%d:%02d", sec / 3600, sec % 3600 / 60), ss = String(format: "%02d", sec % 60)
                        Text(main).font(.system(size: 76, weight: .light, design: .rounded)).monospacedDigit().contentTransition(.opacity).animation(.easeInOut(duration: 0.6), value: main)
                        Text(ss).font(.system(size: 26, weight: .regular, design: .rounded)).monospacedDigit().foregroundStyle(tint).padding(.top, 10)
                            .contentTransition(.opacity).animation(.easeInOut(duration: 0.6), value: ss)
                    }
                    Text(plan.map { "계획 \(hm(Double($0.estimate))) 중 \(Int(pct * 100))%" } ?? "1시간 기준 \(Int(pct * 100))%")
                        .font(.subheadline).foregroundStyle(.secondary)
                }
            }
            .frame(maxWidth: 330, maxHeight: 330).frame(maxWidth: .infinity)
        }
        if let plan, plan.target > 0 {
            VStack(spacing: 8) {
                HStack {
                    Text("진도").foregroundStyle(.secondary); Spacer()
                    Button { step(plan, -1) } label: { Image(systemName: "minus").frame(width: 32, height: 32) }.buttonStyle(.plain).glassPill(Circle())
                    Text("\(plan.progress) / \(plan.target)").font(.headline).monospacedDigit().frame(minWidth: 70)
                    Button { step(plan, 1) } label: { Image(systemName: "plus").frame(width: 32, height: 32) }.buttonStyle(.plain).glassPill(Circle())
                }.font(.subheadline)
                ProgressView(value: Double(plan.progress), total: Double(plan.target)).tint(tint)
            }
        }
        Spacer(minLength: 0)
        HStack(spacing: 12) {
            Button { r.paused ? model.resume() : model.pause() } label: {
                Label(r.paused ? "재개" : "일시정지", systemImage: r.paused ? "play.fill" : "pause.fill").frame(maxWidth: .infinity, minHeight: 50)
            }.buttonStyle(.plain).font(.headline).glassPill(RoundedRectangle(cornerRadius: 18, style: .continuous))
            Button { model.stop() } label: {
                Label("종료", systemImage: "stop.fill").frame(maxWidth: .infinity, minHeight: 50).foregroundStyle(Color(uiColor: .systemBackground))
                    .background(Color(uiColor: .label), in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            }.buttonStyle(.plain).font(.headline)
        }
    }

    private func step(_ p: Plan, _ d: Int) { var x = p; x.progress = max(0, min(p.target, p.progress + d)); model.data.savePlan(x) }

    @ViewBuilder private var idle: some View {
        let today = Clock.key(), now = Date()
        let hourAgo = Clock.hhmm(now.addingTimeInterval(-3600))
        let next = model.data.plans.filter { $0.day == today && !$0.done }.sorted { ($0.startTime ?? "99") < ($1.startTime ?? "99") }
            .first { ($0.startTime ?? "99") >= hourAgo } ?? model.data.plans.first { $0.day == today && !$0.done }
        Text("지금 시작").font(.title2.weight(.bold))
        if let p = model.remote, let s = model.data.subject(p.subject) {
            Label("다른 기기에서 \(s.name) 집중 중", systemImage: "ipad.and.iphone").font(.subheadline).foregroundStyle(.secondary)
        }
        if let next {
            let s = model.data.subject(next.subject)
            Button { model.start(next.subject, plan: next.id) } label: {
                HStack(spacing: 14) {
                    Image(systemName: "play.fill").font(.title3).foregroundStyle(.white).frame(width: 52, height: 52).background(s?.tint ?? .accentColor, in: Circle())
                    VStack(alignment: .leading, spacing: 3) {
                        Text("다음 계획").font(.caption.weight(.semibold)).foregroundStyle(.secondary)
                        Text(next.title).font(.headline).lineLimit(2)
                        Text([next.startTime, s?.name, hm(Double(next.estimate))].compactMap { $0 }.joined(separator: " · ")).font(.caption).foregroundStyle(.secondary)
                    }
                    Spacer(minLength: 0)
                }
                .padding(14).contentShape(Rectangle())
            }
            .buttonStyle(.plain).glassPill(RoundedRectangle(cornerRadius: 22, style: .continuous))
        }
        Text("과목으로 바로").font(.subheadline.weight(.semibold)).foregroundStyle(.secondary).padding(.top, 4)
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 120), spacing: 10)], spacing: 10) {
            ForEach(model.data.courses) { s in
                Button { model.start(s.id) } label: {
                    HStack(spacing: 8) { Circle().fill(s.tint).frame(width: 10, height: 10); Text(s.name).font(.headline); Spacer(minLength: 0) }
                        .padding(.horizontal, 16).frame(minHeight: 52).contentShape(Rectangle())
                }
                .buttonStyle(.plain).background(s.tint.opacity(0.14), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            }
        }
        Spacer(minLength: 0)
    }
}

// MARK: Today rings

struct TodayRings: View {
    @EnvironmentObject var model: AppModel
    var body: some View {
        TimelineView(.periodic(from: .now, by: 30)) { ctx in
            let t = Core.shared.totals(data: model.live(Int64(ctx.date.timeIntervalSince1970 * 1000)), from: Clock.key(), to: Clock.key())
            let total = t.values.reduce(0, +)
            let goal = Double(model.data.courses.reduce(0) { $0 + (model.data.goals[$1.id] ?? 0) })
            let rows = model.data.subjects.filter { (t[$0.id] ?? 0) >= 1 || (!$0.archived && (model.data.goals[$0.id] ?? 0) > 0) }
                .sorted { (t[$0.id] ?? 0) > (t[$1.id] ?? 0) }.prefix(4)
            ViewThatFits(in: .horizontal) {
                HStack(alignment: .center, spacing: 18) {
                ZStack {
                    ForEach(Array(rows.enumerated()), id: \.offset) { i, s in
                        let g = Double(model.data.goals[s.id] ?? 0), m = t[s.id] ?? 0
                        let size = 124 - CGFloat(i) * 26
                        Circle().stroke(s.tint.opacity(0.16), lineWidth: 11).frame(width: size, height: size)
                        Circle().trim(from: 0, to: min(1, g > 0 ? m / g : m / max(1, total))).stroke(s.tint, style: StrokeStyle(lineWidth: 11, lineCap: .round))
                            .rotationEffect(.degrees(-90)).frame(width: size, height: size)
                    }
                }
                .frame(width: 124, height: 124)
                VStack(alignment: .leading, spacing: 6) {
                    Text("오늘 공부").font(.subheadline.weight(.semibold)).foregroundStyle(.secondary).lineLimit(1).fixedSize()
                    Text(hm(total)).font(.system(size: 34, weight: .bold, design: .rounded)).contentTransition(.opacity).minimumScaleFactor(0.7).lineLimit(1)
                    if goal > 0 { Text("목표의 \(Int(total / goal * 100))% · \(hm(goal))").font(.subheadline).foregroundStyle(.secondary).lineLimit(1).minimumScaleFactor(0.8) }
                    VStack(alignment: .leading, spacing: 3) {
                        ForEach(Array(rows)) { s in
                            let g = model.data.goals[s.id] ?? 0
                            HStack(spacing: 6) { Circle().fill(s.tint).frame(width: 7, height: 7); Text(s.name); Text(g > 0 ? "\(hm(t[s.id] ?? 0)) / \(hm(Double(g)))" : hm(t[s.id] ?? 0)).foregroundStyle(.secondary) }
                                .font(.caption).lineLimit(1)
                        }
                    }.padding(.top, 2)
                }
                    Spacer(minLength: 0)
                }
                VStack(alignment: .leading, spacing: 14) {
                ZStack {
                    ForEach(Array(rows.enumerated()), id: \.offset) { i, s in
                        let g = Double(model.data.goals[s.id] ?? 0), m = t[s.id] ?? 0
                        let size = 124 - CGFloat(i) * 26
                        Circle().stroke(s.tint.opacity(0.16), lineWidth: 11).frame(width: size, height: size)
                        Circle().trim(from: 0, to: min(1, g > 0 ? m / g : m / max(1, total))).stroke(s.tint, style: StrokeStyle(lineWidth: 11, lineCap: .round))
                            .rotationEffect(.degrees(-90)).frame(width: size, height: size)
                    }
                }
                .frame(width: 124, height: 124)
                VStack(alignment: .leading, spacing: 6) {
                    Text("오늘 공부").font(.subheadline.weight(.semibold)).foregroundStyle(.secondary).lineLimit(1).fixedSize()
                    Text(hm(total)).font(.system(size: 34, weight: .bold, design: .rounded)).contentTransition(.opacity).minimumScaleFactor(0.7).lineLimit(1)
                    if goal > 0 { Text("목표의 \(Int(total / goal * 100))% · \(hm(goal))").font(.subheadline).foregroundStyle(.secondary).lineLimit(1).minimumScaleFactor(0.8) }
                    VStack(alignment: .leading, spacing: 3) {
                        ForEach(Array(rows)) { s in
                            let g = model.data.goals[s.id] ?? 0
                            HStack(spacing: 6) { Circle().fill(s.tint).frame(width: 7, height: 7); Text(s.name); Text(g > 0 ? "\(hm(t[s.id] ?? 0)) / \(hm(Double(g)))" : hm(t[s.id] ?? 0)).foregroundStyle(.secondary) }
                                .font(.caption).lineLimit(1)
                        }
                    }.padding(.top, 2)
                }
                }
            }
            .padding(22)
            .frame(maxWidth: .infinity, alignment: .leading)
            .glassCard(28)
        }
    }
}

// MARK: Week

struct WeekCard: View {
    @EnvironmentObject var model: AppModel
    var body: some View {
        let today = Clock.key(), monday = Clock.monday(of: today)
        let days = (0..<7).map { Clock.add(monday, days: $0) }
        let data = model.live()
        let per = Core.shared.perDay(data: data, days: days), last = Core.shared.perDay(data: data, days: days.map { Clock.add($0, days: -7) })
        let idx = days.firstIndex(of: today) ?? 6
        let diff = per.reduce(0, +) - last.prefix(idx + 1).reduce(0, +)
        let top = max(1, per.max() ?? 1)
        VStack(alignment: .leading, spacing: 14) {
            HStack(alignment: .firstTextBaseline) {
                Text("이번 주").font(.headline); Text(hm(per.reduce(0, +))).font(.subheadline).foregroundStyle(.secondary)
                Spacer()
                Text("지난주보다 " + (diff >= 0 ? "+" : "−") + hm(abs(diff))).font(.footnote.weight(.semibold)).foregroundStyle(diff >= 0 ? .green : .orange)
            }
            HStack(alignment: .bottom, spacing: 10) {
                ForEach(0..<7, id: \.self) { i in
                    VStack(spacing: 6) {
                        RoundedRectangle(cornerRadius: 7, style: .continuous)
                            .fill(i == idx ? Color(hex: "#6366f1") : i < idx ? Color(hex: "#6366f1").opacity(0.5) : Color.primary.opacity(0.08))
                            .frame(height: max(8, 86 * per[i] / top))
                        Text(["월", "화", "수", "목", "금", "토", "일"][i]).font(.caption.weight(i == idx ? .bold : .regular)).foregroundStyle(i <= idx ? .primary : .secondary)
                    }.frame(maxWidth: .infinity)
                }
            }
            .frame(height: 112, alignment: .bottom)
        }
        .padding(22)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .glassCard(28)
    }
}

// MARK: Next (plans and calendar in one timeline)

struct NextCard: View {
    @EnvironmentObject var model: AppModel
    @EnvironmentObject var calendar: CalendarFeed
    var add: () -> Void
    private struct Item: Identifiable { var id: String; var time: Date?; var label: String; var title: String; var detail: String; var color: Color; var plan: Plan?; var event: Bool; var done: Bool; var study: String? = nil }

    var body: some View {
        TimelineView(.periodic(from: .now, by: 60)) { ctx in
            let items = build(ctx.date)
            let nowIndex = items.firstIndex { ($0.time ?? .distantFuture) > ctx.date } ?? items.count
            VStack(alignment: .leading, spacing: 10) {
                HStack(alignment: .firstTextBaseline) { Text("이어서 할 일").font(.headline); Spacer(); Text("계획 + 일정").font(.caption).foregroundStyle(.secondary) }
                if items.isEmpty { Text("오늘 남은 계획이나 일정이 없어요").font(.subheadline).foregroundStyle(.secondary).padding(.vertical, 8) }
                ScrollView(showsIndicators: false) {
                    VStack(alignment: .leading, spacing: 8) {
                        ForEach(Array(items.enumerated()), id: \.element.id) { i, it in
                            if i == nowIndex { nowLine(ctx.date) }
                            row(it)
                        }
                        if nowIndex == items.count && !items.isEmpty { nowLine(ctx.date) }
                    }
                }
                Button(action: add) {
                    Label("계획 추가", systemImage: "plus").font(.subheadline.weight(.semibold)).frame(maxWidth: .infinity, minHeight: 44)
                        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(Color.primary.opacity(0.2), style: StrokeStyle(lineWidth: 1.5, dash: [5, 4])))
                }.buttonStyle(.plain).foregroundStyle(.secondary)
            }
            .padding(20)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .glassCard(28)
        }
    }

    private func nowLine(_ d: Date) -> some View {
        HStack(spacing: 8) { Text("지금").font(.caption.weight(.bold)).foregroundStyle(.red).frame(width: 42, alignment: .leading); Capsule().fill(.red).frame(height: 2) }
    }

    @ViewBuilder private func row(_ it: Item) -> some View {
        HStack(alignment: .top, spacing: 10) {
            Text(it.label).font(.caption.monospacedDigit()).foregroundStyle(.secondary).frame(width: 42, alignment: .leading).padding(.top, 10)
            HStack(alignment: .top, spacing: 8) {
                if let p = it.plan {
                    Button { var x = p; x.done.toggle(); model.data.savePlan(x) } label: {
                        Image(systemName: p.done ? "checkmark.circle.fill" : "circle").font(.title3).foregroundStyle(p.done ? it.color : .secondary)
                    }.buttonStyle(.plain).accessibilityLabel(p.done ? "미완료로" : "완료")
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(it.title).font(.subheadline.weight(.semibold)).strikethrough(it.done).lineLimit(2)
                    Text(it.detail).font(.caption).foregroundStyle(.secondary).lineLimit(1)
                }
                Spacer(minLength: 0)
                if let p = it.plan, !p.done, model.running?.planId != p.id {
                    Button { model.start(p.subject, plan: p.id) } label: { Image(systemName: "play.fill").font(.caption).frame(width: 30, height: 30) }
                        .buttonStyle(.plain).glassPill(Circle()).accessibilityLabel(p.title + " 시작")
                }
                if let id = it.study, model.running == nil {
                    Button { model.start(id) } label: { Image(systemName: "play.fill").font(.caption).frame(width: 30, height: 30) }
                        .buttonStyle(.plain).glassPill(Circle()).accessibilityLabel(it.title + " 시작")
                }
            }
            .padding(.horizontal, 10).padding(.vertical, 9)
            .background { if it.event { RoundedRectangle(cornerRadius: 14, style: .continuous).strokeBorder(it.color.opacity(0.6), lineWidth: 1.5) } else { RoundedRectangle(cornerRadius: 14, style: .continuous).fill(it.color.opacity(0.14)) } }
        }
        .opacity(it.done ? 0.5 : 1)
    }

    private func build(_ now: Date) -> [Item] {
        let today = Clock.key(now), f = Clock.timeFormat
        var out: [Item] = model.data.plans.filter { $0.day == today }.map { p in
            let s = model.data.subject(p.subject)
            let time = p.startTime.flatMap { t -> Date? in
                let parts = t.split(separator: ":").compactMap { Int($0) }
                return parts.count == 2 ? Calendar.current.date(bySettingHour: parts[0], minute: parts[1], second: 0, of: now) : nil
            }
            let detail = [s?.name, hm(Double(p.estimate)), p.target > 0 ? "\(p.progress)/\(p.target)" : nil].compactMap { $0 }.joined(separator: " · ")
            return Item(id: "p" + p.id, time: time, label: p.startTime ?? "–", title: p.title, detail: detail, color: s?.tint ?? .accentColor, plan: p, event: false, done: p.done)
        }
        let subjects = model.data.subjects
        out += calendar.events.filter { !$0.allDay && Calendar.current.isDate($0.start, inSameDayAs: now) && $0.end > now.addingTimeInterval(-3600) }.map { e in
            let study = studySubject(e.title, subjects)
            return Item(id: "e" + e.id, time: e.start, label: f.string(from: e.start), title: e.clean, detail: "캘린더 · " + f.string(from: e.start) + "–" + f.string(from: e.end),
                 color: study?.tint ?? Color(hex: e.color ?? "#3b82f6"), plan: nil, event: true, done: false, study: e.end > now ? study?.id : nil)
        }
        return out.sorted { ($0.time ?? .distantFuture) < ($1.time ?? .distantFuture) }
    }
}

// MARK: Ribbon

/// The day's 288 five-minute cells; tap to open the full grid and session list.
struct RibbonCard: View {
    @EnvironmentObject var model: AppModel
    var open: () -> Void
    var body: some View {
        TimelineView(.periodic(from: .now, by: 60)) { ctx in
            let cells = Core.shared.dayCells(data: model.live(Int64(ctx.date.timeIntervalSince1970 * 1000)), day: Clock.key(ctx.date))
            let colors = Dictionary(uniqueKeysWithValues: model.data.subjects.map { ($0.id, $0.tint) })
            let c = Calendar.current.dateComponents([.hour, .minute], from: ctx.date)
            let slot = Double(c.hour! * 12) + Double(c.minute!) / 5
            Button(action: open) {
                VStack(alignment: .leading, spacing: 8) {
                    HStack { Text("오늘의 288칸").font(.subheadline.weight(.semibold)); Spacer(); Text("눌러서 5분 기록 열기").font(.caption).foregroundStyle(.secondary); Image(systemName: "chevron.right").font(.caption).foregroundStyle(.tertiary) }
                    GeometryReader { g in
                        let w = g.size.width / 288
                        Canvas { ctx2, size in
                            for i in 0..<288 {
                                let rect = CGRect(x: CGFloat(i) * w, y: 0, width: max(1, w - 1), height: size.height)
                                if let s = cells[i]?.subject, let col = colors[s] { ctx2.fill(Path(rect), with: .color(col)) }
                                else { ctx2.fill(Path(rect), with: .color(Color.primary.opacity(Double(i) < slot ? 0.09 : 0.04))) }
                            }
                            ctx2.fill(Path(CGRect(x: CGFloat(slot) * w - 1, y: -4, width: 2, height: size.height + 8)), with: .color(.primary))
                        }
                    }
                    .frame(height: 30).clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
                    HStack { ForEach(["00", "06", "12", "18", "24"], id: \.self) { h in Text(h).font(.caption2.monospacedDigit()).foregroundStyle(.secondary); if h != "24" { Spacer() } } }
                }
                .padding(.horizontal, 20).padding(.vertical, 16).contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .glassCard(24)
        }
    }
}
