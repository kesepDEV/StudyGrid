package app.studygrid

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

data class Plan(
 val id: String, val title: String, val subject: String, val day: LocalDate,
 val estimate: Int, val actualSeconds: Long = 0, val done: Boolean = false,
 val progress: Int = 0, val target: Int = 0, val carriedFrom: LocalDate? = null,val startTime:String?=null
)

val ambientItems = linkedMapOf(
 "clock" to "시계", "spotify" to "Spotify 현재 재생", "calendarNow" to "현재 일정",
 "calendarNext" to "다음 일정", "task" to "진행 중인 과제", "focus" to "집중 시간", "goal" to "목표 달성률"
)

class PlannerStorage(private val context: Context, private val user: String?) {
 private val prefs = context.getSharedPreferences("studygrid-planner-v1", Context.MODE_PRIVATE)
 private val prefix = user ?: "guest"
 fun read(): JSONObject = JSONObject(SessionDatabase(context).use{it.document(prefix,"planner")}?:prefs.getString(prefix, "{}") ?: "{}")
 fun save(value: JSONObject) { if(SessionDatabase(context).use{it.updateDocument(prefix,"planner",value.toString())})return; prefs.edit().putString(prefix, value.toString()).apply() }
}

fun newPlan(title: String, subject: String, day: LocalDate, estimate: Int, target: Int) =
 Plan(UUID.randomUUID().toString(), title.trim(), subject, day, estimate, target = target)
