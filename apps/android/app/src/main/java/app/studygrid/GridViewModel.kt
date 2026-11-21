package app.studygrid

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

class GridViewModel(app:Application):AndroidViewModel(app) {
 private val repo=Repository(app)
 var grid by mutableStateOf(repo.load());private set
 var running by mutableStateOf(repo.timer());private set
 var user by mutableStateOf(repo.user);private set
 var message by mutableStateOf("기기에 저장");private set
 var busy by mutableStateOf(false);private set
 var plans by mutableStateOf<List<Plan>>(emptyList()); private set
 var goals by mutableStateOf<Map<String,Int>>(emptyMap()); private set
 var brightness by mutableStateOf(30); private set
 var visible by mutableStateOf(defaultVisibility()); private set
 private fun defaultVisibility() = ambientItems.keys.associateWith { it in listOf("clock","task","focus","goal") }
 private fun loadPlanner() {
  val root = runCatching { PlannerStorage(getApplication(), user).read() }.getOrElse { org.json.JSONObject() }
  val rows = root.optJSONArray("plans") ?: org.json.JSONArray()
  plans = (0 until rows.length()).mapNotNull { index -> runCatching {
   val p = rows.getJSONObject(index)
   Plan(p.getString("id"), p.getString("title"), p.getString("subject"), java.time.LocalDate.parse(p.getString("day")),
    p.getInt("estimate"), p.optLong("actualSeconds"), p.optBoolean("done"), p.optInt("progress"),
    p.optInt("target"), p.optString("carriedFrom").takeIf { it.isNotBlank() }?.let(java.time.LocalDate::parse))
  }.getOrNull() }
  val g = root.optJSONObject("goals") ?: org.json.JSONObject()
  goals = g.keys().asSequence().associateWith { g.optInt(it) }
  brightness = root.optInt("brightness", 30)
  val v = root.optJSONObject("visible")
  visible = defaultVisibility().mapValues { (key, default) -> v?.optBoolean(key, default) ?: default }
 }
 private fun savePlanner() {
  val rows = org.json.JSONArray()
  plans.forEach { p -> rows.put(org.json.JSONObject().put("id",p.id).put("title",p.title)
   .put("subject",p.subject).put("day",p.day.toString()).put("estimate",p.estimate)
   .put("actualSeconds",p.actualSeconds).put("done",p.done).put("progress",p.progress).put("target",p.target)
   .put("carriedFrom",p.carriedFrom?.toString())) }
  PlannerStorage(getApplication(), user).save(org.json.JSONObject().put("plans",rows)
   .put("goals",org.json.JSONObject(goals)).put("brightness",brightness).put("visible",org.json.JSONObject(visible)))
 }
 fun updatePlan(plan:Plan) {
  plans = if(plans.any { it.id == plan.id }) plans.map { if(it.id == plan.id) plan else it } else plans+plan
  savePlanner()
 }
 fun goal(id:String, minutes:Int) { goals = goals+(id to minutes); savePlanner() }
 fun ambientBrightness(value:Int) { brightness=value; savePlanner() }
 fun ambientItem(id:String, value:Boolean) { visible=visible+(id to value); savePlanner() }
 fun startPlan(plan:Plan) {
  if(running!=null || plan.done)return
  running=Running(System.currentTimeMillis(),plan.subject,plan.id)
  repo.saveTimer(running)
 }
 val configured get()=repo.configured
 init { loadPlanner(); viewModelScope.launch {while(true){delay(30000);if(user!=null)sync()}} }
 private fun update(value:GridState){grid=value;repo.save(value)}
 fun paint(day:String,slot:Int,subject:String?){update(grid.paint(day,slot,subject))}
 fun addSubject(name:String){if(name.isBlank())return;update(grid.copy(subjects=grid.subjects+Subject(UUID.randomUUID().toString(),name.trim().take(40),listOf("#b45387","#0284c7","#7c3aed")[grid.subjects.size%3])))}
 fun toggle(subject:String?){val timer=running;if(timer!=null){val end=System.currentTimeMillis(); plans.find { it.id==timer.planId }?.let { updatePlan(it.copy(actualSeconds=it.actualSeconds+((end-timer.start).coerceAtLeast(0)/1000))) };update(grid.stop(timer,end));running=null;repo.saveTimer(null)}else if(subject!=null){running=Running(System.currentTimeMillis(),subject);repo.saveTimer(running)}else message="과목을 선택해 주세요."}
 fun login(email:String,password:String,signup:Boolean){if(busy)return;busy=true;viewModelScope.launch {try{val logged=repo.login(email,password,signup);if(logged){user=repo.user;grid=repo.load();running=repo.timer();loadPlanner();message="로그인 완료"}else message="인증 메일을 확인해 주세요."}catch(e:Exception){message=e.message?:"로그인 실패"}finally{busy=false}}}
 fun logout(){if(busy)return;repo.logout();user=null;grid=repo.load();running=repo.timer();loadPlanner();message="기기에 저장"}
 fun sync(){if(user==null||busy)return;busy=true;viewModelScope.launch {try{val remote=repo.sync(grid);update(grid.merge(remote));message="동기화 완료"}catch(e:Exception){message="동기화 대기: ${e.message}"}finally{busy=false}}}
}
