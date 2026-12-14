import SwiftUI

struct TodayView: View {
    @EnvironmentObject var model: AppModel
    @Binding var day: String
    @State var tool: String? = "math"
    @State var erasing = false
    @State var ambient = ProcessInfo.processInfo.arguments.contains("-ambient")

    var body: some View {
        GeometryReader { geo in
            ScrollView {
                let wide = geo.size.width > 820
                let layout = wide ? AnyLayout(HStackLayout(alignment: .top, spacing: 20)) : AnyLayout(VStackLayout(spacing: 20))
                layout {
                    VStack(spacing: 20) {
                        if day == Clock.key() { FocusCard() }
                        GridCard(day: day, tool: erasing ? nil : tool, erasing: $erasing, pick: { tool = $0; erasing = false })
                    }
                    .frame(maxWidth: .infinity)
                    VStack(spacing: 20) {
                        SummaryCard(day: day)
                        if day == Clock.key() { EventsCard() }
                        PlansToday(day: day)
                        SessionsCard(day: day)
                    }
                    .frame(width: wide ? min(380, geo.size.width * 0.36) : nil)
                }
                .padding(24)
            }
            .background(Color(.systemGroupedBackground))
        }
        .navigationTitle(day == Clock.key() ? "오늘" : Clock.label(day, weekday: false))
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button { day = Clock.add(day, days: -1) } label: { Image(systemName: "chevron.left") }
                Button(Clock.label(day)) { day = Clock.key() }.disabled(day == Clock.key())
                Button { day = Clock.add(day, days: 1) } label: { Image(systemName: "chevron.right") }.disabled(day >= Clock.key())
                Button { ambient = true } label: { Label("Ambient", systemImage: "moon.stars") }
            }
        }
        .onAppear { if model.data.subject(tool) == nil { tool = model.data.courses.first?.id } }
        .fullScreenCover(isPresented: $ambient) { AmbientView(close: { ambient = false }) }
    }
}

// MARK: Focus

struct FocusCard: View {
    @EnvironmentObject var model: AppModel
    var body: some View {
        Card {
            if let r = model.running {
                let s = model.data.subject(r.subject)
                VStack(alignment: .leading, spacing: 16) {
                    HStack(spacing: 8) {
                        Circle().fill(s?.tint ?? .gray).frame(width: 10, height: 10)
                        Text((s?.name ?? "공부") + (r.paused ? " · 일시정지" : " 집중 중")).font(.headline)
                        if let p = model.data.plans.first(where: { $0.id == r.planId }) { Text(p.title).foregroundStyle(.secondary).lineLimit(1) }
                        Spacer()
                    }
                    TimelineView(.periodic(from: .now, by: 1)) { ctx in
                        Text(stopwatch(r.elapsed(Int64(ctx.date.timeIntervalSince1970 * 1000))))
                            .font(.system(size: 72, weight: .light, design: .rounded)).monospacedDigit()
                            .contentTransition(.opacity)
                    }
                    HStack(spacing: 12) {
                        Button { r.paused ? model.resume() : model.pause() } label: {
                            Label(r.paused ? "재개" : "일시정지", systemImage: r.paused ? "play.fill" : "pause.fill").frame(maxWidth: .infinity)
                        }.buttonStyle(.bordered).controlSize(.large)
                        Button(role: .destructive) { model.finish() } label: {
                            Label("종료", systemImage: "stop.fill").frame(maxWidth: .infinity)
                        }.buttonStyle(.borderedProminent).controlSize(.large).tint(.red)
                    }
                }
            } else {
                VStack(alignment: .leading, spacing: 16) {
                    if let p = model.remote, let s = model.data.subject(p.subject) {
                        Label("다른 기기에서 \(s.name) 집중 중", systemImage: "ipad.and.iphone").font(.subheadline).foregroundStyle(.secondary)
                    }
                    Text("집중 시작").font(.headline)
                    SubjectChips(selected: model.selected) { model.selected = $0 }
                    Button { if let s = model.selected { model.start(s) } } label: {
                        Label("시작", systemImage: "play.fill").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent).controlSize(.large).disabled(model.selected == nil)
                }
            }
        }
    }
}

struct SubjectChips: View {
    @EnvironmentObject var model: AppModel
    var selected: String?
    var eraser: Bool = false
    var erasing: Bool = false
    var onErase: (() -> Void)? = nil
    var pick: (String) -> Void
    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(model.data.courses) { s in
                    let on = !erasing && selected == s.id
                    Button { pick(s.id) } label: {
                        HStack(spacing: 6) { Circle().fill(s.tint).frame(width: 9, height: 9); Text(s.name) }
                            .padding(.horizontal, 14).padding(.vertical, 8)
                            .background(on ? s.tint.opacity(0.22) : Color(.tertiarySystemFill), in: Capsule())
                            .overlay(Capsule().strokeBorder(on ? s.tint : .clear, lineWidth: 1.5))
                    }.buttonStyle(.plain)
                }
                if eraser {
                    Button { onErase?() } label: {
                        Label("지우개", systemImage: "eraser").padding(.horizontal, 14).padding(.vertical, 8)
                            .background(erasing ? Color.secondary.opacity(0.25) : Color(.tertiarySystemFill), in: Capsule())
                    }.buttonStyle(.plain)
                }
            }
        }
    }
}

// MARK: Grid

/// 24 rows × 12 five-minute cells. Drag across cells to paint them with the chosen subject (or erase).
struct GridCard: View {
    @EnvironmentObject var model: AppModel
    let day: String
    let tool: String?
    @Binding var erasing: Bool
    var pick: (String) -> Void
    @State var stroke: [Int] = []

    var body: some View {
        Card("5분 기록") {
            SubjectChips(selected: tool, eraser: true, erasing: erasing, onErase: { erasing.toggle() }, pick: pick)
            TimelineView(.periodic(from: .now, by: 60)) { ctx in
                let now = Int64(ctx.date.timeIntervalSince1970 * 1000)
                let cells = Core.shared.dayCells(data: model.live(now), day: day)
                let subjects = Dictionary(uniqueKeysWithValues: model.data.subjects.map { ($0.id, $0.tint) })
                let comps = Calendar.current.dateComponents([.hour, .minute], from: ctx.date)
                let nowSlot = day == Clock.key() ? (comps.hour! * 12 + comps.minute! / 5) : -1
                let paint = erasing ? nil : tool.flatMap { subjects[$0] }
                GeometryReader { geo in
                    let label: CGFloat = 30, gap: CGFloat = 3
                    let w = (geo.size.width - label - gap * 11) / 12, h: CGFloat = 22
                    Canvas { g, _ in
                        for hour in 0..<24 {
                            let y = CGFloat(hour) * (h + gap)
                            g.draw(Text(String(format: "%02d", hour)).font(.caption2.monospacedDigit()).foregroundStyle(.secondary), at: CGPoint(x: 12, y: y + h / 2))
                            for m in 0..<12 {
                                let slot = hour * 12 + m
                                let rect = CGRect(x: label + CGFloat(m) * (w + gap), y: y, width: w, height: h)
                                let path = Path(roundedRect: rect, cornerRadius: 5, style: .continuous)
                                if stroke.contains(slot) {
                                    g.fill(path, with: .color(paint ?? Color(.tertiarySystemFill)))
                                    if paint == nil { g.stroke(path, with: .color(.secondary), style: StrokeStyle(lineWidth: 1, dash: [3, 3])) }
                                } else if let c = cells[slot], let s = c.subject {
                                    let total = c.portions.values.reduce(0, +)
                                    if total > 0 && c.portions.count > 1 {
                                        g.fill(path, with: .color(Color(.tertiarySystemFill)))
                                        g.drawLayer { layer in
                                            layer.clip(to: path)
                                            var x = rect.minX
                                            for (id, ms) in c.portions.sorted(by: { $0.value > $1.value }) {
                                                let part = rect.width * ms / max(total, 300000)
                                                layer.fill(Path(CGRect(x: x, y: rect.minY, width: part, height: rect.height)), with: .color(subjects[id] ?? .gray))
                                                x += part
                                            }
                                        }
                                    } else {
                                        let share = total > 0 ? min(1, total / 300000) : 1
                                        g.fill(path, with: .color(Color(.tertiarySystemFill)))
                                        g.fill(Path(roundedRect: CGRect(x: rect.minX, y: rect.minY, width: rect.width * share, height: rect.height), cornerRadius: 5, style: .continuous), with: .color(subjects[s] ?? .gray))
                                    }
                                } else {
                                    g.fill(path, with: .color(slot < nowSlot || (nowSlot < 0 && day < Clock.key()) ? Color(.tertiarySystemFill) : Color(.quaternarySystemFill)))
                                }
                                if slot == nowSlot { g.stroke(path, with: .color(.primary), lineWidth: 1.5) }
                            }
                        }
                    }
                    .contentShape(Rectangle())
                    .gesture(DragGesture(minimumDistance: 0).onChanged { v in
                        let col = Int((v.location.x - label) / (w + gap)), row = Int(v.location.y / (h + gap))
                        guard (0..<12).contains(col), (0..<24).contains(row), v.location.x >= label else { return }
                        let slot = row * 12 + col
                        if let first = stroke.first { stroke = Array(min(first, slot)...max(first, slot)) } else { stroke = [slot] }
                    }.onEnded { _ in
                        model.paint(day: day, slots: stroke, subject: erasing ? nil : tool); stroke = []
                    })
                }
                .frame(height: 24 * 22 + 23 * 3)
            }
        }
    }
}

// MARK: Side cards

struct SummaryCard: View {
    @EnvironmentObject var model: AppModel
    let day: String
    var body: some View {
        TimelineView(.periodic(from: .now, by: 30)) { ctx in
            let t = Core.shared.totals(data: model.live(Int64(ctx.date.timeIntervalSince1970 * 1000)), from: day, to: day)
            let total = t.values.reduce(0, +)
            let goal = model.data.courses.reduce(0) { $0 + (model.data.goals[$1.id] ?? 0) }
            Card(day == Clock.key() ? "오늘 공부" : "이날 공부") {
                HStack(alignment: .firstTextBaseline) {
                    Text(hm(total)).font(.system(size: 40, weight: .semibold, design: .rounded)).contentTransition(.opacity)
                    Spacer()
                    if goal > 0 { Text("목표 \(hm(Double(goal))) · \(Int(total / Double(goal) * 100))%").font(.subheadline).foregroundStyle(.secondary) }
                }
                if goal > 0 { ProgressView(value: min(1, total / Double(goal))).tint(Color(hex: "#6366f1")) }
                ForEach(model.data.subjects.filter { (t[$0.id] ?? 0) >= 1 || (!$0.archived && (model.data.goals[$0.id] ?? 0) > 0) }) { s in
                    let m = t[s.id] ?? 0, g = Double(model.data.goals[s.id] ?? 0)
                    VStack(alignment: .leading, spacing: 6) {
                        HStack { Circle().fill(s.tint).frame(width: 8, height: 8); Text(s.name); Spacer(); Text(g > 0 ? "\(hm(m)) / \(hm(g))" : hm(m)).foregroundStyle(.secondary).monospacedDigit() }.font(.subheadline)
                        if g > 0 { ProgressView(value: min(1, m / g)).tint(s.tint) }
                    }
                }
            }
        }
    }
}

struct SessionsCard: View {
    @EnvironmentObject var model: AppModel
    let day: String
    @State var confirm: Session?
    var body: some View {
        let start = Int64(Clock.date(day).timeIntervalSince1970 * 1000), end = start + 86_400_000
        let rows = model.data.sessions.flatMap { s in s.spans.filter { $0.start < end && $0.start + $0.ms > start }.map { (s, $0) } }.sorted { $0.1.start < $1.1.start }
        Card("집중 기록") {
            if rows.isEmpty { Text("이날 집중 기록이 없어요").foregroundStyle(.secondary).font(.subheadline) }
            ForEach(Array(rows.enumerated()), id: \.offset) { _, row in
                let (s, span) = row, sub = model.data.subject(s.subject)
                HStack(spacing: 10) {
                    RoundedRectangle(cornerRadius: 2).fill(sub?.tint ?? .gray).frame(width: 4, height: 30)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(sub?.name ?? "삭제된 과목").font(.subheadline.weight(.medium))
                        Text(time(span.start) + " – " + time(span.start + span.ms)).font(.caption).foregroundStyle(.secondary).monospacedDigit()
                    }
                    Spacer()
                    Text(hm(Double(span.ms) / 60000)).font(.subheadline).foregroundStyle(.secondary)
                }
                .contentShape(Rectangle())
                .contextMenu { Button("기록 삭제", systemImage: "trash", role: .destructive) { confirm = s } }
            }
        }
        .confirmationDialog("이 집중 기록을 삭제할까요?", isPresented: Binding(get: { confirm != nil }, set: { if !$0 { confirm = nil } }), titleVisibility: .visible) {
            Button("삭제", role: .destructive) { if let c = confirm { model.data.removeSession(c.id) } }
        } message: { Text("이 기록 때문에 지웠던 칸도 함께 되돌아가요.") }
    }
    private func time(_ ms: Int64) -> String { let f = DateFormatter(); f.dateFormat = "HH:mm"; return f.string(from: Date(timeIntervalSince1970: Double(ms) / 1000)) }
}

struct EventsCard: View {
    @EnvironmentObject var calendar: CalendarFeed
    var body: some View {
        let today = calendar.events.filter { Calendar.current.isDateInToday($0.start) || ($0.start < Date() && $0.end > Date()) }
        if !today.isEmpty {
            Card("오늘 일정") {
                ForEach(today) { e in
                    HStack(spacing: 10) {
                        RoundedRectangle(cornerRadius: 2).fill(Color(hex: e.color ?? "#6366f1")).frame(width: 4, height: 28)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(e.title).font(.subheadline.weight(.medium)).lineLimit(1)
                            Text(e.allDay ? "종일" : e.start.formatted(date: .omitted, time: .shortened) + " – " + e.end.formatted(date: .omitted, time: .shortened)).font(.caption).foregroundStyle(.secondary)
                        }
                        Spacer()
                    }
                    .opacity(e.end < Date() ? 0.5 : 1)
                }
            }
        }
    }
}
