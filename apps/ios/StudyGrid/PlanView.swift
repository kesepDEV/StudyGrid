import SwiftUI

struct PlanView: View {
    @EnvironmentObject var model: AppModel
    @EnvironmentObject var calendar: CalendarFeed
    @Binding var day: String
    /// 0 일간 · 1 주간 · 2 월간 (the month grid picks the day whose plans are listed under it)
    @State var mode = ProcessInfo.processInfo.arguments.contains("-month") ? 2 : 1
    @State var editing: Plan?
    var week: Bool { mode == 1 }

    var body: some View {
        let from = week ? Clock.monday(of: day) : day, to = week ? Clock.add(Clock.monday(of: day), days: 6) : day
        let plans = model.data.plans.filter { $0.day >= from && $0.day <= to }.sorted { ($0.day, $0.startTime ?? "99") < ($1.day, $1.startTime ?? "99") }
        let events = calendar.range.filter { e in let d = Clock.key(e.start); return d >= from && d <= to && studySubject(e.title, model.data.subjects) != nil }
        let days = Array(Set(plans.map(\.day) + events.map { Clock.key($0.start) })).sorted()
        ScrollView {
            VStack(spacing: 20) {
                Card {
                    HStack {
                        Picker("", selection: $mode) { Text("일간").tag(0); Text("주간").tag(1); Text("월간").tag(2) }.pickerStyle(.segmented).frame(width: 260)
                        Spacer()
                        Text(week ? Clock.label(from, weekday: false) + " – " + Clock.label(to, weekday: false) : Clock.label(day)).foregroundStyle(.secondary)
                        Spacer()
                        Text("\(plans.filter(\.done).count) / \(plans.count) 완료").font(.subheadline.weight(.medium))
                    }
                }
                if mode == 2 { Card { MonthGrid(day: $day) } }
                if days.isEmpty {
                    Card { ContentUnavailableView("계획이 없어요", systemImage: "checklist", description: Text("오른쪽 위 + 로 과제를 추가해 보세요.")) }
                }
                ForEach(days, id: \.self) { d in
                    Card(Clock.label(d) + (d == Clock.key() ? " · 오늘" : "")) {
                        ForEach(events.filter { Clock.key($0.start) == d }) { e in CalendarRow(event: e) }
                        ForEach(plans.filter { $0.day == d }) { p in PlanRow(plan: p, edit: { editing = p }); if p.id != plans.last(where: { $0.day == d })?.id { Divider() } }
                    }
                }
                GoalsCard()
            }
            .padding(24)
        }
        .background(AuraBackground())
        .navigationTitle("계획")
        .toolbar {
            ToolbarItemGroup(placement: .topBarTrailing) {
                Button { day = mode == 2 ? MonthGrid.shift(day, by: -1) : Clock.add(day, days: week ? -7 : -1) } label: { Image(systemName: "chevron.left") }
                Button("오늘") { day = Clock.key() }
                Button { day = mode == 2 ? MonthGrid.shift(day, by: 1) : Clock.add(day, days: week ? 7 : 1) } label: { Image(systemName: "chevron.right") }
                Button { editing = Plan(["day": .string(day < Clock.key() ? Clock.key() : day), "subject": .str(model.data.courses.first?.id)]) } label: { Label("계획 추가", systemImage: "plus") }
            }
        }
        .sheet(item: $editing) { p in PlanEditor(plan: p) }
        .task(id: String(day.prefix(7))) { await calendar.loadMonth(of: day, model) }
    }
}

/// A /sg Calendar event among the day's plans: read-only, but it can start its subject.
struct CalendarRow: View {
    @EnvironmentObject var model: AppModel
    let event: CalEvent
    var body: some View {
        let s = studySubject(event.title, model.data.subjects)
        HStack(spacing: 14) {
            Image(systemName: "calendar").font(.title3).foregroundStyle(s?.tint ?? .gray)
            VStack(alignment: .leading, spacing: 4) {
                Text(event.clean).font(.body.weight(.medium))
                Text(event.allDay ? "캘린더 · 종일" : "캘린더 · \(Clock.hhmm(event.start))–\(Clock.hhmm(event.end))").font(.caption).foregroundStyle(.secondary).monospacedDigit()
            }
            Spacer()
            if let s, Clock.key(event.start) == Clock.key(), model.running == nil {
                Button { model.start(s.id) } label: { Image(systemName: "play.fill") }.buttonStyle(.bordered).buttonBorderShape(.circle).accessibilityLabel(event.clean + " 시작")
            }
        }.padding(.vertical, 4)
    }
}

struct PlanRow: View {
    @EnvironmentObject var model: AppModel
    let plan: Plan
    var edit: () -> Void
    var body: some View {
        let s = model.data.subject(plan.subject), spent = model.data.spent(plan)
        HStack(alignment: .top, spacing: 14) {
            Button { var p = plan; p.done.toggle(); model.data.savePlan(p) } label: {
                Image(systemName: plan.done ? "checkmark.circle.fill" : "circle").font(.title2).foregroundStyle(plan.done ? (s?.tint ?? .accentColor) : .secondary)
            }.buttonStyle(.plain)
            VStack(alignment: .leading, spacing: 6) {
                Text(plan.title).font(.body.weight(.medium)).strikethrough(plan.done, color: .secondary).foregroundStyle(plan.done ? .secondary : .primary)
                HStack(spacing: 6) {
                    if let t = plan.startTime { Text(t).monospacedDigit() }
                    Circle().fill(s?.tint ?? .gray).frame(width: 7, height: 7)
                    Text(s?.name ?? "과목 없음")
                    Text("· 예상 \(hm(Double(plan.estimate))) · 실제 \(hm(spent / 60))")
                }.font(.caption).foregroundStyle(.secondary)
                if plan.target > 0 {
                    HStack {
                        ProgressView(value: Double(plan.progress), total: Double(plan.target)).tint(s?.tint)
                        Stepper("\(plan.progress) / \(plan.target)", value: Binding(get: { plan.progress }, set: { v in var p = plan; p.progress = max(0, min(plan.target, v)); model.data.savePlan(p) }), in: 0...plan.target)
                            .font(.caption).fixedSize()
                    }
                }
            }
            Spacer()
            if !plan.done && plan.day == Clock.key() {
                Button { model.start(plan.subject, plan: plan.id) } label: { Image(systemName: "play.fill") }
                    .buttonStyle(.bordered).buttonBorderShape(.circle).disabled(model.running?.planId == plan.id)
            }
            Menu { actions } label: { Image(systemName: "ellipsis").frame(width: 36, height: 36).contentShape(Rectangle()) }.foregroundStyle(.secondary).accessibilityLabel("계획 편집")
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
        .contextMenu { actions }
        .onTapGesture(count: 2, perform: edit)
    }
    @ViewBuilder private var actions: some View {
        Button("수정", systemImage: "pencil", action: edit)
        if !plan.done { Button("다음 날로 이월", systemImage: "arrow.turn.down.right") { var p = plan; p.carriedFrom = p.day; p.day = Clock.add(p.day, days: 1); model.data.savePlan(p) } }
        Button("삭제", systemImage: "trash", role: .destructive) { model.data.deletePlan(plan.id) }
    }
}

struct PlanEditor: View {
    @EnvironmentObject var model: AppModel
    @Environment(\.dismiss) private var dismiss
    @State var plan: Plan
    @State var hasTime = false
    @State var time = Date()
    var body: some View {
        NavigationStack {
            Form {
                TextField("과제 또는 문제집", text: $plan.title)
                Picker("과목", selection: $plan.subject) { ForEach(model.data.courses) { s in Label { Text(s.name) } icon: { Circle().fill(s.tint) }.tag(s.id) } }
                DatePicker("날짜", selection: Binding(get: { Clock.date(plan.day) }, set: { plan.day = Clock.key($0) }), displayedComponents: .date)
                Toggle("시작 시간", isOn: $hasTime)
                if hasTime { DatePicker("시간", selection: $time, displayedComponents: .hourAndMinute) }
                Stepper("예상 시간 \(hm(Double(plan.estimate)))", value: $plan.estimate, in: 5...1440, step: 5)
                Stepper(plan.target > 0 ? "문제 수/페이지 \(plan.target)" : "문제 수/페이지 없음", value: $plan.target, in: 0...10000)
            }
            .navigationTitle(model.data.plans.contains { $0.id == plan.id } ? "계획 수정" : "계획 추가")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("취소") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("저장") {
                        var p = plan; p.title = p.title.trimmingCharacters(in: .whitespaces)
                        p.startTime = hasTime ? Clock.hhmm(time) : nil
                        p.progress = min(p.progress, p.target)
                        model.data.savePlan(p); dismiss()
                    }.disabled(plan.title.trimmingCharacters(in: .whitespaces).isEmpty || plan.subject.isEmpty)
                }
            }
            .onAppear {
                if let t = plan.startTime { hasTime = true; if let d = Clock.timeFormat.date(from: t) { time = Calendar.current.date(bySettingHour: Calendar.current.component(.hour, from: d), minute: Calendar.current.component(.minute, from: d), second: 0, of: Date()) ?? Date() } }
            }
        }
    }
}

struct GoalsCard: View {
    @EnvironmentObject var model: AppModel
    var body: some View {
        Card("과목별 일일 목표") {
            ForEach(model.data.courses) { s in
                let g = model.data.goals[s.id] ?? 0
                Stepper(value: Binding(get: { g }, set: { model.data.setGoal(s.id, max(0, min(1440, $0))) }), in: 0...1440, step: 10) {
                    HStack { Circle().fill(s.tint).frame(width: 8, height: 8); Text(s.name); Spacer(); Text(g > 0 ? hm(Double(g)) : "없음").foregroundStyle(.secondary) }
                }
            }
        }
    }
}

/// The month at a glance: up to three plans a day as subject-coloured titles, a check when every plan of a past day
/// is done, today ringed. Tapping a day selects it; its plans are listed under the grid.
struct MonthGrid: View {
    @EnvironmentObject var model: AppModel
    @EnvironmentObject var calendar: CalendarFeed
    @Binding var day: String

    static func date(_ key: String) -> Date {
        let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyy-MM-dd"
        return f.date(from: key) ?? .now
    }
    static func key(_ d: Date) -> String {
        let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyy-MM-dd"; return f.string(from: d)
    }
    /// The same day of another month (clamped to its length).
    static func shift(_ key: String, by months: Int) -> String {
        Self.key(Calendar.current.date(byAdding: .month, value: months, to: date(key)) ?? date(key))
    }

    var body: some View {
        let cal = Calendar.current, picked = Self.date(day)
        let first = cal.date(from: cal.dateComponents([.year, .month], from: picked)) ?? picked
        let count = cal.range(of: .day, in: .month, for: first)?.count ?? 30
        let lead = cal.component(.weekday, from: first) - 1
        let prefix = String(day.prefix(7)), today = Clock.key()
        let monthPlans = model.data.plans.filter { $0.day.hasPrefix(prefix) }
        let byDay = Dictionary(grouping: monthPlans, by: \.day)
        let subjects = model.data.subjects
        let events = Dictionary(grouping: calendar.range.filter { studySubject($0.title, subjects) != nil }, by: { Clock.key($0.start) })
        VStack(spacing: 10) {
            HStack {
                Text(first, format: .dateTime.year().month(.wide)).font(.title3.weight(.bold))
                Spacer()
                Text("계획 \(monthPlans.count)개 · 완료 \(monthPlans.filter(\.done).count)").font(.subheadline).foregroundStyle(.secondary)
            }
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 6), count: 7), spacing: 6) {
                ForEach(Array("일월화수목금토"), id: \.self) { d in
                    Text(String(d)).font(.caption.weight(.semibold)).foregroundStyle(d == "일" ? .red : d == "토" ? .blue : .secondary)
                }
                ForEach(0..<(lead + count), id: \.self) { i in
                    if i < lead { Color.clear.frame(height: 92) } else {
                        let n = i - lead + 1, key = prefix + "-" + String(format: "%02d", n)
                        let list = (byDay[key] ?? []).sorted { ($0.startTime ?? "99") < ($1.startTime ?? "99") }
                        let cals = events[key] ?? []
                        let allDone = !list.isEmpty && list.allSatisfy(\.done) && key <= today
                        Button { day = key } label: {
                            VStack(alignment: .leading, spacing: 3) {
                                HStack(spacing: 4) {
                                    Text("\(n)").font(.subheadline.weight(.bold)).monospacedDigit()
                                        .foregroundStyle(key == today ? Color.white : i % 7 == 0 ? .red : i % 7 == 6 ? .blue : .primary)
                                        .padding(.horizontal, key == today ? 6 : 0).background(key == today ? Capsule().fill(Color.accentColor) : nil)
                                    Spacer(minLength: 0)
                                    if allDone { Image(systemName: "checkmark").font(.caption2.weight(.bold)).foregroundStyle(.green) }
                                }
                                ForEach(cals.prefix(3)) { e in
                                    Text(e.clean).font(.caption2).lineLimit(1).padding(.horizontal, 5).padding(.vertical, 1).frame(maxWidth: .infinity, alignment: .leading)
                                        .overlay(RoundedRectangle(cornerRadius: 5).strokeBorder((studySubject(e.title, subjects)?.tint ?? .gray).opacity(0.6)))
                                }
                                ForEach(list.prefix(max(0, 3 - cals.count))) { p in
                                    let tint = model.data.subject(p.subject)?.tint ?? .gray
                                    Text(p.title).font(.caption2).lineLimit(1).strikethrough(p.done).foregroundStyle(p.done ? .secondary : .primary)
                                        .padding(.horizontal, 5).padding(.vertical, 1).frame(maxWidth: .infinity, alignment: .leading)
                                        .background(tint.opacity(p.done ? 0.12 : 0.22), in: RoundedRectangle(cornerRadius: 5))
                                }
                                if list.count + cals.count > 3 { Text("+\(list.count + cals.count - 3)").font(.caption2).foregroundStyle(.secondary) }
                                Spacer(minLength: 0)
                            }
                            .padding(6).frame(maxWidth: .infinity, minHeight: 92, alignment: .topLeading)
                            .background(key == day ? Color.accentColor.opacity(0.14) : Color.primary.opacity(0.04), in: RoundedRectangle(cornerRadius: 12))
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(key == day ? Color.accentColor.opacity(0.6) : .clear, lineWidth: 1.5))
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("\(n)일 계획 \(list.count + cals.count)개" + (allDone ? " 모두 완료" : ""))
                    }
                }
            }
        }
    }
}
