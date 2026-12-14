import Foundation

/// The home screen's headline: a short line in the voice of a study assistant that looks at
/// the time, what is running, today's progress, what comes next and the last few days.
/// Several lines fit most moments; the one shown changes every ten minutes.
@MainActor struct Greeting {
    var title: String
    var subtitle: String

    static func make(model: AppModel, events: [CalEvent], now: Date = Date(), name: String) -> Greeting {
        let cal = Calendar.current
        let hour = cal.component(.hour, from: now)
        let today = Clock.key(now)
        let you = name.isEmpty ? "" : name + "님, "
        let youEnd = name.isEmpty ? "" : ", " + name + "님"
        let live = model.live(Int64(now.timeIntervalSince1970 * 1000))
        let todayMin = Core.shared.totals(data: live, from: today, to: today).values.reduce(0, +)
        let goal = Double(model.data.courses.reduce(0) { $0 + (model.data.goals[$1.id] ?? 0) })
        let pct = goal > 0 ? todayMin / goal : 0
        let left = max(0, goal - todayMin)
        let plans = model.data.plans.filter { $0.day == today }
        let remaining = plans.filter { !$0.done }
        let hhmm = Clock.hhmm(now)
        let nextPlan = remaining.filter { $0.id != model.running?.planId }.sorted { ($0.startTime ?? "99") < ($1.startTime ?? "99") }.first { ($0.startTime ?? "99") >= hhmm }
        let nextEvent = events.first { !$0.allDay && $0.start > now && cal.isDate($0.start, inSameDayAs: now) }
        let yesterday = Core.shared.totals(data: model.data, from: Clock.add(today, days: -1), to: Clock.add(today, days: -1)).values.reduce(0, +)
        let lastDays = Core.shared.perDay(data: model.data, days: (1...30).map { Clock.add(today, days: -$0) })
        let streak = lastDays.prefix { $0 >= 1 }.count + (todayMin >= 1 ? 1 : 0)
        func until(_ d: Date) -> String { hm(max(1, d.timeIntervalSince(now) / 60)) }

        var c: [Greeting] = []
        func add(_ t: String, _ s: String) { c.append(Greeting(title: t, subtitle: s)) }

        if let r = model.running {
            let sub = model.data.subject(r.subject)?.name ?? "공부"
            let mins = Double(r.elapsed(Int64(now.timeIntervalSince1970 * 1000))) / 60000
            let plan = model.data.plans.first { $0.id == r.planId }
            if r.paused {
                add("잠깐 쉬어가는 중", "숨 고르고 오세요. 돌아오면 \(sub) 이어서 시작할게요.")
                add("쉬는 것도 공부예요", "물 한 잔 마시고 오면 집중이 다시 붙을 거예요.")
            } else {
                add("\(sub) \(hm(mins))째 집중 중", mins >= 50 ? "꽤 오래 달렸어요. 한 세트 끝나면 5분만 쉬어가요." : "지금 흐름 좋아요. 이대로만 가요.")
                if let plan { add("「\(plan.title)」 진행 중", "예상 \(hm(Double(plan.estimate))) 중 \(hm(model.data.spent(plan) / 60 + mins))째예요.") }
                if goal > 0 && left > 0 { add("목표까지 \(hm(left))", "지금 페이스면 오늘 목표 충분히 닿아요.") }
                if let e = nextEvent { add("\(Clock.hhmm(e.start)) \(e.title)까지 \(until(e.start))", "그 전까지 이 흐름 지켜볼게요.") }
            }
        } else {
            switch hour {
            case 0..<5:
                if todayMin >= 1 || yesterday >= 1 {
                    add("이 시간까지 고생 많았어요", "\(you)오늘은 여기까지 해도 충분해요. 푹 자야 내일 머리가 돌아가요.")
                    add("늦은 밤이에요", "잠이 기억을 정리해줘요. 오늘 한 \(hm(max(todayMin, yesterday))), 자는 동안 내 것이 될 거예요.")
                } else {
                    add("아직 안 자고 있네요", "\(you)지금은 공부보다 잠이 더 남는 시간이에요.")
                }
            case 5..<11:
                add("좋은 아침이에요" + youEnd, nextPlan.map { "오늘 첫 계획은 \($0.startTime.map { $0 + " " } ?? "")「\($0.title)」이에요." } ?? "오늘 계획을 하나만 정해두면 하루가 훨씬 가벼워져요.")
                if yesterday >= 1 { add("어제 \(hm(yesterday)) 했어요", "그 리듬 그대로 오늘도 시작해볼까요?") }
                add("아침 머리가 제일 맑아요", "어려운 과목을 지금 해두면 오후가 편해요.")
            case 11..<14:
                add("점심 전후 한 세트 어때요", todayMin >= 1 ? "오전에 \(hm(todayMin)) 해뒀어요. 밥 먹고 가볍게 이어가요." : "가볍게 30분만 시작해도 오후가 달라져요.")
                add("에너지 충전 시간", "점심 먹고 졸리면 10분 산책이 커피보다 나아요.")
            case 14..<18:
                if todayMin < 1 { add("아직 늦지 않았어요", "\(you)지금 30분만 시작하면 오늘이 달라져요.") }
                else { add("오후도 잘 가고 있어요", "오늘 \(hm(todayMin))째예요." + (goal > 0 ? " 목표의 \(Int(pct * 100))%." : "")) }
                add("오후의 집중 타임", "가장 길게 앉아 있을 수 있는 시간이에요. 큰 계획 하나 끝내봐요.")
            case 18..<22:
                add("저녁 시간이에요" + youEnd, goal > 0 && left > 0 ? "오늘 목표까지 \(hm(left)) 남았어요. 하나씩 해봐요." : "오늘 한 걸 정리하면서 마무리해봐요.")
                add("하루의 마지막 스퍼트", remaining.isEmpty ? "계획은 다 끝냈어요. 복습 한 바퀴면 완벽해요." : "남은 계획 \(remaining.count)개, 제일 가벼운 것부터 가요.")
            default:
                add("오늘도 수고했어요" + youEnd, todayMin >= 1 ? "\(hm(todayMin)) 쌓았어요. 내일 첫 계획만 정해두고 쉬어요." : "내일은 30분부터 시작해봐요.")
                add("정리할 시간", "오답 한 문제만 다시 보고 자면 기억이 오래가요.")
            }
            if goal > 0 && pct >= 1 { add("오늘 목표 달성!", "\(hm(todayMin)) 했어요. 남는 시간은 마음 편하게 써도 돼요.") }
            else if goal > 0 && pct >= 0.7 { add("목표의 \(Int(pct * 100))%", "\(hm(left))만 더 하면 오늘 목표 끝이에요.") }
            if let p = nextPlan, let t = p.startTime { add("다음은 \(t) 「\(p.title)」", "\(model.data.subject(p.subject)?.name ?? "") \(hm(Double(p.estimate))) · 시간 되면 알려드릴게요.") }
            if let e = nextEvent {
                let gap = e.start.timeIntervalSince(now) / 60
                add("\(Clock.hhmm(e.start)) \(e.title)", gap >= 40 ? "\(until(e.start)) 남았어요. 그 전에 한 세트 충분해요." : "곧이에요. 준비해서 나가요.")
            }
            if !plans.isEmpty && remaining.isEmpty { add("오늘 계획 전부 끝!", "\(plans.count)개 다 해냈어요. 정말 잘했어요.") }
        }
        if streak >= 3 { add("\(streak)일 연속 공부 중", "꾸준함이 제일 센 무기예요. 오늘도 이어가요.") }
        if c.isEmpty { add("오늘도 함께할게요", "계획 하나 정하고 시작해봐요.") }

        // Same line for ten minutes, then the next one.
        let slot = (cal.ordinality(of: .day, in: .era, for: now) ?? 0) * 144 + hour * 6 + cal.component(.minute, from: now) / 10
        return c[slot % c.count]
    }
}
