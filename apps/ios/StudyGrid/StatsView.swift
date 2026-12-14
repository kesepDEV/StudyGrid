import SwiftUI
import Charts

struct StatsView: View {
    @EnvironmentObject var model: AppModel
    @State var range = 7

    var body: some View {
        TimelineView(.periodic(from: .now, by: 60)) { ctx in
            let data = model.live(Int64(ctx.date.timeIntervalSince1970 * 1000))
            let today = Clock.key(ctx.date)
            ScrollView {
                VStack(spacing: 20) {
                    WeeklyReport(data: data, today: today)
                    Card("기간별 공부", trailing: AnyView(Picker("", selection: $range) { Text("7일").tag(7); Text("30일").tag(30) }.pickerStyle(.segmented).frame(width: 160))) {
                        let days = (0..<range).map { Clock.add(today, days: $0 - range + 1) }
                        let per = Core.shared.perDay(data: data, days: days)
                        let total = per.reduce(0, +)
                        HStack(spacing: 28) {
                            Stat(label: "합계", value: hm(total))
                            Stat(label: "하루 평균", value: hm(total / Double(range)))
                            Stat(label: "공부한 날", value: "\(per.filter { $0 > 0 }.count)일")
                        }
                        Chart(days.indices, id: \.self) { i in
                            BarMark(x: .value("날짜", Clock.date(days[i]), unit: .day), y: .value("시간", per[i] / 60))
                                .foregroundStyle(days[i] == today ? Color(hex: "#6366f1") : Color(hex: "#6366f1").opacity(0.45)).cornerRadius(4)
                        }
                        .chartYAxisLabel("시간").frame(height: 220)
                        let t = Core.shared.totals(data: data, from: days[0], to: today)
                        let subjects = model.data.subjects.filter { (t[$0.id] ?? 0) >= 1 }.sorted { (t[$0.id] ?? 0) > (t[$1.id] ?? 0) }
                        if !subjects.isEmpty {
                            Divider()
                            Chart(subjects) { s in
                                BarMark(x: .value("분", (t[s.id] ?? 0) / 60), y: .value("과목", s.name)).foregroundStyle(s.tint).cornerRadius(4)
                                    .annotation(position: .trailing) { Text(hm(t[s.id] ?? 0)).font(.caption).foregroundStyle(.secondary) }
                            }
                            .chartXAxisLabel("시간").frame(height: CGFloat(subjects.count) * 36 + 30)
                        }
                    }
                }
                .padding(24)
            }
            .background(Color(.systemGroupedBackground))
        }
        .navigationTitle("분석")
    }
}

struct Stat: View {
    let label: String, value: String
    var body: some View {
        VStack(alignment: .leading, spacing: 4) { Text(label).font(.caption).foregroundStyle(.secondary); Text(value).font(.title2.weight(.semibold)).monospacedDigit() }
    }
}

/// This week so far against the same days last week (same as apps/web/app/WeeklyReport.tsx).
struct WeeklyReport: View {
    @EnvironmentObject var model: AppModel
    let data: StudyData, today: String
    var body: some View {
        let monday = Clock.monday(of: today)
        let days = (0..<7).map { Clock.add(monday, days: $0) }, before = days.map { Clock.add($0, days: -7) }
        let per = Core.shared.perDay(data: data, days: days), last = Core.shared.perDay(data: data, days: before)
        let upto = days.firstIndex(of: today) ?? 6
        let week = per.reduce(0, +), diff = week - last.prefix(upto + 1).reduce(0, +)
        let top = max(1, (per + last).max() ?? 1)
        let names = ["월", "화", "수", "목", "금", "토", "일"]
        let t = Core.shared.totals(data: data, from: monday, to: days[6])
        Card("이번 주 리포트", trailing: AnyView(Text(Clock.label(monday, weekday: false) + " – " + Clock.label(days[6], weekday: false)).font(.subheadline).foregroundStyle(.secondary))) {
            HStack(alignment: .firstTextBaseline, spacing: 14) {
                Text(hm(week)).font(.system(size: 40, weight: .semibold, design: .rounded))
                Text(week == 0 && last.reduce(0, +) == 0 ? "첫 주예요" : "지난주 같은 기간보다 " + (diff >= 0 ? "+" : "−") + hm(abs(diff)))
                    .font(.subheadline.weight(.medium)).foregroundStyle(diff >= 0 ? .green : .red)
            }
            HStack(alignment: .bottom, spacing: 12) {
                ForEach(0..<7, id: \.self) { i in
                    VStack(spacing: 6) {
                        GeometryReader { g in
                            ZStack(alignment: .bottom) {
                                RoundedRectangle(cornerRadius: 8, style: .continuous).fill(Color(.tertiarySystemFill))
                                RoundedRectangle(cornerRadius: 8, style: .continuous).fill(Color(hex: "#6366f1").opacity(i > upto ? 0.35 : 1))
                                    .frame(height: g.size.height * per[i] / top)
                                if last[i] > 0 {
                                    Capsule().fill(Color.primary.opacity(0.5)).frame(height: 3).offset(y: -g.size.height * last[i] / top + 1.5)
                                }
                            }
                        }
                        Text(names[i]).font(.caption).foregroundStyle(i == upto ? .primary : .secondary)
                    }
                }
            }
            .frame(height: 150)
            HStack(spacing: 10) {
                let best = per.indices.max { per[$0] < per[$1] } ?? 0
                Fact(label: "공부한 날", value: "\(per.filter { $0 > 0 }.count)일")
                Fact(label: "가장 많이 한 날", value: per[best] > 0 ? "\(names[best])요일 · \(hm(per[best]))" : "–")
                Fact(label: "지난주 전체", value: hm(last.reduce(0, +)))
            }
            let subjects = model.data.subjects.filter { (t[$0.id] ?? 0) >= 1 }.sorted { (t[$0.id] ?? 0) > (t[$1.id] ?? 0) }.prefix(3)
            if !subjects.isEmpty {
                HStack(spacing: 8) {
                    ForEach(Array(subjects)) { s in
                        HStack(spacing: 6) { Circle().fill(s.tint).frame(width: 8, height: 8); Text("\(s.name) \(hm(t[s.id] ?? 0))") }
                            .font(.caption).padding(.horizontal, 10).padding(.vertical, 6).background(Color(.tertiarySystemFill), in: Capsule())
                    }
                }
            }
        }
    }
}

struct Fact: View {
    let label: String, value: String
    var body: some View {
        VStack(alignment: .leading, spacing: 3) { Text(label).font(.caption).foregroundStyle(.secondary); Text(value).font(.subheadline.weight(.semibold)).lineLimit(2) }
            .padding(12).frame(maxWidth: .infinity, alignment: .leading).background(Color(.tertiarySystemFill), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
    }
}
