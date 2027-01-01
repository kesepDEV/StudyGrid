import SwiftUI

/// The full 5-minute grid of one day and its focus sessions (opened from the home ribbon).
struct RecordView: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.dismiss) var dismiss
    @State var day = Clock.key()
    @State var tool: String? = nil
    @State var erasing = false

    var body: some View {
        GeometryReader { geo in
            ScrollView {
                let wide = geo.size.width > 820
                let layout = wide ? AnyLayout(HStackLayout(alignment: .top, spacing: 20)) : AnyLayout(VStackLayout(spacing: 20))
                layout {
                    GridCard(day: day, tool: erasing ? nil : tool, erasing: $erasing, pick: { tool = $0; erasing = false }).frame(maxWidth: .infinity)
                    SessionsCard(day: day).frame(width: wide ? min(360, geo.size.width * 0.34) : nil)
                }
                .padding(24)
            }
            .background(AuraBackground())
        }
        .navigationTitle(day == Clock.key() ? "오늘의 5분 기록" : Clock.label(day))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("닫기") { dismiss() } }
            ToolbarItemGroup(placement: .primaryAction) {
                Button { day = Clock.add(day, days: -1) } label: { Image(systemName: "chevron.left") }
                Button("오늘") { day = Clock.key() }.disabled(day == Clock.key())
                Button { day = Clock.add(day, days: 1) } label: { Image(systemName: "chevron.right") }.disabled(day >= Clock.key())
            }
        }
        .onAppear { if model.data.subject(tool) == nil { tool = model.data.courses.first?.id } }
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
    @EnvironmentObject var calendar: CalendarFeed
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
                let plan = GridPlan(calendar.events, model.data.subjects, day: day)
                GeometryReader { geo in
                    let label: CGFloat = 30, gap: CGFloat = 3
                    let w = (geo.size.width - label - gap * 11) / 12, h: CGFloat = 22
                    ZStack(alignment: .topLeading) {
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
                                    if let tint = plan.tint[slot] { g.fill(path, with: .color(tint.opacity(0.3))) }
                                }
                                if slot == nowSlot { g.stroke(path, with: .color(.primary), lineWidth: 1.5) }
                            }
                        }
                    }
                    .contentShape(Rectangle())
                    // /sg 계획 이름을 칸 위에 겹쳐 표시 (드래그는 아래 Canvas로 통과)
                    ForEach(plan.labels) { l in
                        Text(l.text).font(.caption2.weight(.semibold)).lineLimit(1).truncationMode(.tail)
                            .padding(.horizontal, 4)
                            .frame(width: CGFloat(l.len) * w + CGFloat(l.len - 1) * gap, height: h)
                            .offset(x: label + CGFloat(l.from) * (w + gap), y: CGFloat(l.hour) * (h + gap))
                            .allowsHitTesting(false)
                    }
                    }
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

/// /sg 캘린더 일정: 칸별 과목 색과, 일정마다 가장 넓게 걸친 시간 줄에 하나씩 붙는 이름.
struct GridPlan {
    struct Label: Identifiable { let id: String, hour: Int, from: Int, len: Int, text: String }
    var tint: [Color?] = Array(repeating: nil, count: 288)
    var labels: [Label] = []

    init(_ events: [CalEvent], _ subjects: [Subject], day: String) {
        let start = Calendar.current.startOfDay(for: Clock.date(day)), end = start.addingTimeInterval(86400)
        var owner: [String?] = Array(repeating: nil, count: 288), found: [String: (CalEvent, Subject)] = [:]
        for e in events {
            guard let s = studySubject(e.title, subjects) else { continue }
            found[e.id] = (e, s)
            var t = max(start.timeIntervalSince1970, (e.start.timeIntervalSince1970 / 300).rounded(.down) * 300)
            while t < min(end.timeIntervalSince1970, e.end.timeIntervalSince1970) {
                let c = Calendar.current.dateComponents([.hour, .minute], from: Date(timeIntervalSince1970: t))
                let i = c.hour! * 12 + c.minute! / 5
                if (0..<288).contains(i), owner[i] == nil { owner[i] = e.id; tint[i] = s.tint }
                t += 300
            }
        }
        var best: [String: Label] = [:], order: [String] = []
        for hour in 0..<24 {
            var m = 0
            while m < 12 {
                guard let id = owner[hour * 12 + m], let pair = found[id] else { m += 1; continue }
                let (e, s) = pair
                var n = m
                while n < 12 && owner[hour * 12 + n] == id { n += 1 }
                if best[id] == nil { order.append(id) }
                if (best[id]?.len ?? 0) < n - m {
                    let rest = String(e.title.dropFirst(3)).trimmingCharacters(in: .whitespaces)
                    let tail = (rest.hasPrefix(s.name) ? String(rest.dropFirst(s.name.count)) : rest).trimmingCharacters(in: .whitespaces)
                    best[id] = Label(id: id, hour: hour, from: m, len: n - m, text: tail.isEmpty ? s.name : s.name + " · " + tail)
                }
                m = n
            }
        }
        labels = order.compactMap { best[$0] }
    }
}

/// 제목이 /sg로 시작하고 바로 뒤에 등록된 과목 이름(가장 긴 일치)이 오면 그 과목. 보관된 과목은 제외. 웹·안드로이드와 같은 규칙.
func studySubject(_ title: String, _ subjects: [Subject]) -> Subject? {
    guard title.hasPrefix("/sg") else { return nil }
    let rest = String(title.dropFirst(3))
    return subjects.filter { s in
        !s.archived && !s.name.isEmpty && rest.hasPrefix(s.name) && (rest.count == s.name.count || rest.dropFirst(s.name.count).first?.isWhitespace == true)
    }.max { $0.name.count < $1.name.count }
}

extension CalEvent {
    /// "/sg수학 수1" → "수학 · 수1"; other titles stay as they are.
    @MainActor var clean: String {
        guard title.hasPrefix("/sg") else { return title }
        let rest = String(title.dropFirst(3)).trimmingCharacters(in: .whitespaces)
        guard let s = studySubject(title, AppModel.current?.data.subjects ?? []) else { return rest.isEmpty ? "(제목 없음)" : rest }
        let tail = String(rest.dropFirst(s.name.count)).trimmingCharacters(in: .whitespaces)
        return tail.isEmpty ? s.name : s.name + " · " + tail
    }
}

// MARK: Side cards

struct SessionsCard: View {
    @EnvironmentObject var model: AppModel
    let day: String
    @State var confirm: Session?
    @State var trimming: Session?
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
                    Menu {
                        Button("끝난 시각 수정", systemImage: "clock.arrow.circlepath") { trimming = s }
                        Button("기록 삭제", systemImage: "trash", role: .destructive) { confirm = s }
                    } label: { Image(systemName: "ellipsis").frame(width: 36, height: 36).contentShape(Rectangle()) }.foregroundStyle(.secondary).accessibilityLabel("기록 편집")
                }
                .contentShape(Rectangle())
                .contextMenu { Button("기록 삭제", systemImage: "trash", role: .destructive) { confirm = s } }
            }
        }
        .sheet(item: $trimming) { s in
            EndTimeSheet(title: "기록 수정", subject: model.data.subject(s.subject)?.name ?? "공부", start: s.spans.map(\.start).min() ?? 0, end: s.spans.map { $0.start + $0.ms }.max() ?? 0,
                         save: { model.data.trimSession(s.id, end: $0) })
        }
        .confirmationDialog("이 집중 기록을 삭제할까요?", isPresented: Binding(get: { confirm != nil }, set: { if !$0 { confirm = nil } }), titleVisibility: .visible) {
            Button("삭제", role: .destructive) { if let c = confirm { model.data.removeSession(c.id) } }
        } message: { Text("이 기록 때문에 지웠던 칸도 함께 되돌아가요.") }
    }
    private func time(_ ms: Int64) -> String { return Clock.hhmm(Date(timeIntervalSince1970: Double(ms) / 1000)) }
}

